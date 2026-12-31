//go:build !windows

package main

import (
	"fmt"
	"os/exec"
)

func hideWindow(cmd *exec.Cmd) {}
func isAdmin() bool            { return true }
func relaunchElevated() bool   { return false }
func openExternal(url string)  { fmt.Println("open:", url) }

// runWindow is the native WebView2 window on Windows; elsewhere (dev only)
// it just prints the local UI address and blocks.
func runWindow(url string) {
	fmt.Println("Mardin:", url)
	select {}
}
