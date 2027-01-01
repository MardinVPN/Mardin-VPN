//go:build windows

package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"syscall"
	"unsafe"

	"github.com/jchv/go-webview2"
)

func hideWindow(cmd *exec.Cmd) {
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
}

// isAdmin probes elevation with the built-in Windows "net session"
// command. Administrator rights are needed to create the TUN adapter
// and VPN routes; Windows itself asks the user for consent (runas in
// relaunchElevated below) and the app never elevates silently.
func isAdmin() bool {
	cmd := exec.Command("net", "session")
	hideWindow(cmd)
	return cmd.Run() == nil
}

var (
	shell32       = syscall.NewLazyDLL("shell32.dll")
	shellExecuteW = shell32.NewProc("ShellExecuteW")
	user32        = syscall.NewLazyDLL("user32.dll")
	messageBoxW   = user32.NewProc("MessageBoxW")
)

func relaunchElevated() bool {
	exe, err := os.Executable()
	if err != nil {
		return false
	}
	verb, _ := syscall.UTF16PtrFromString("runas")
	file, _ := syscall.UTF16PtrFromString(exe)
	cwd, _ := syscall.UTF16PtrFromString(exeDir())
	r, _, _ := shellExecuteW.Call(0,
		uintptr(unsafe.Pointer(verb)),
		uintptr(unsafe.Pointer(file)),
		0,
		uintptr(unsafe.Pointer(cwd)),
		1) // SW_SHOWNORMAL
	return r > 32
}

// openExternal opens a link (e.g. the Telegram channel) in the default
// browser/app. The app UI itself never opens in a browser.
func openExternal(url string) {
	verb, _ := syscall.UTF16PtrFromString("open")
	file, _ := syscall.UTF16PtrFromString(url)
	shellExecuteW.Call(0,
		uintptr(unsafe.Pointer(verb)),
		uintptr(unsafe.Pointer(file)),
		0, 0,
		1) // SW_SHOWNORMAL
}

func messageBox(title, text string) {
	t, _ := syscall.UTF16PtrFromString(title)
	b, _ := syscall.UTF16PtrFromString(text)
	messageBoxW.Call(0,
		uintptr(unsafe.Pointer(b)),
		uintptr(unsafe.Pointer(t)),
		0x00000030) // MB_OK | MB_ICONWARNING
}

// runWindow shows the local web UI in a native WebView2 window and blocks
// until the window is closed. If the WebView2 runtime is missing it shows
// a message box with a download hint instead of opening a browser.
func runWindow(url string) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()

	// Persist WebView2 data (incl. localStorage promo counters) under
	// %LocalAppData%\Mardin so it survives restarts and works even when
	// the exe folder is read-only.
	dataPath := ""
	if cache, err := os.UserCacheDir(); err == nil {
		dataPath = filepath.Join(cache, "Mardin", "WebView2")
	} else {
		dataPath = filepath.Join(os.TempDir(), "Mardin", "WebView2")
	}
	os.MkdirAll(dataPath, 0o755)

	w := webview2.NewWithOptions(webview2.WebViewOptions{
		AutoFocus: true,
		DataPath:  dataPath,
		WindowOptions: webview2.WindowOptions{
			Title:  "Mardin",
			Width:  480,
			Height: 840,
			IconId: 2, // RT_GROUP_ICON id in rsrc_windows_amd64.syso
			Center: true,
		},
	})
	if w == nil {
		messageBox("Mardin",
			"برای اجرای Mardin به Microsoft Edge WebView2 Runtime نیاز است که روی این ویندوز پیدا نشد.\n\n"+
				"آن را از آدرس زیر نصب کنید و دوباره برنامه را اجرا کنید:\n"+
				"https://developer.microsoft.com/en-us/microsoft-edge/webview2/")
		return
	}
	defer w.Destroy()
	w.Navigate(url)
	w.Run()
}
