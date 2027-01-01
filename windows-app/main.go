package main

import (
	"bufio"
	"crypto/rand"
	"crypto/subtle"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	neturl "net/url"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Placeholder addresses in the public code: they do not connect.
// Point these at your own HTTPS-hosted files (see PRIVACY.md).
const configURL = "https://example.com/config.txt"
const configMirror = "https://example.com/config.txt"
const aboutURL = "https://example.com/about.txt"
const aboutMirror = "https://example.com/about.txt"

// Fallback only: the live channel link is read from config/about.txt.
const defaultChannelURL = "https://t.me/MardinVPN_Official"

// parseAboutURL returns the first non-comment line of config/about.txt
// only when it is an https://t.me/<channel> link, so a compromised
// list host cannot point the channel button anywhere else.
func parseAboutURL(text string) string {
	for _, line := range strings.Split(text, "\n") {
		line = strings.TrimSpace(line)
		if line == "" || strings.HasPrefix(line, "#") {
			continue
		}
		if u, err := neturl.Parse(line); err == nil && u.Scheme == "https" &&
			(u.Host == "t.me" || u.Host == "telegram.me") && u.User == nil {
			return line
		}
		return ""
	}
	return ""
}

// fetchChannelURL reads the Telegram channel link from config/about.txt
// (primary first, then the mirror), falling back to the default.
func fetchChannelURL() string {
	for _, u := range []string{aboutURL, aboutMirror} {
		client := &http.Client{Timeout: 8 * time.Second}
		req, _ := http.NewRequest("GET", u, nil)
		req.Header.Set("User-Agent", "Mardin-Windows/0.1")
		req.Header.Set("Cache-Control", "no-cache")
		resp, err := client.Do(req)
		if err != nil {
			continue
		}
		b, err := io.ReadAll(io.LimitReader(resp.Body, 64*1024))
		resp.Body.Close()
		if err == nil && resp.StatusCode == 200 {
			if url := parseAboutURL(string(b)); url != "" {
				return url
			}
		}
	}
	return defaultChannelURL
}

type state struct {
	mu          sync.Mutex
	countries   []Country
	connected   bool
	countryIdx  int
	since       time.Time
	up, down    int64 // bytes/sec
	totalUp     int64
	totalDown   int64
	pingMs      int
	lastErr     string
	cmd         *exec.Cmd
	logTail     []string
	trafficStop chan struct{}
	clashSecret string
}

var st = &state{countryIdx: -1, pingMs: -1}

func exeDir() string {
	p, err := os.Executable()
	if err != nil {
		return "."
	}
	return filepath.Dir(p)
}

func fetchCountries() error {
	var body []byte
	var lastErr error
	for _, u := range []string{configURL, configMirror} {
		client := &http.Client{Timeout: 15 * time.Second}
		req, _ := http.NewRequest("GET", u, nil)
		req.Header.Set("User-Agent", "Mardin-Windows/0.1")
		req.Header.Set("Cache-Control", "no-cache")
		resp, err := client.Do(req)
		if err != nil {
			lastErr = err
			continue
		}
		b, err := io.ReadAll(io.LimitReader(resp.Body, 1_000_001))
		resp.Body.Close()
		if err == nil && resp.StatusCode == 200 && len(b) <= 1_000_000 {
			body = b
			break
		}
		lastErr = fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	if body == nil {
		return lastErr
	}
	countries := parseConfigText(string(body))
	if len(countries) == 0 {
		return fmt.Errorf("no servers in config")
	}
	st.mu.Lock()
	st.countries = countries
	st.mu.Unlock()
	return nil
}

func pingServer(s Server) int {
	start := time.Now()
	conn, err := net.DialTimeout("tcp", net.JoinHostPort(s.Host, strconv.Itoa(s.Port)), 3*time.Second)
	if err != nil {
		return -1
	}
	conn.Close()
	return int(time.Since(start).Milliseconds())
}

func connect(idx int) error {
	st.mu.Lock()
	if st.connected {
		st.mu.Unlock()
		return fmt.Errorf("already connected")
	}
	if idx < 0 || idx >= len(st.countries) {
		st.mu.Unlock()
		return fmt.Errorf("bad country")
	}
	country := st.countries[idx]
	st.mu.Unlock()
	if country.Premium {
		return fmt.Errorf("premium")
	}
	secretBytes := make([]byte, 16)
	if _, err := rand.Read(secretBytes); err != nil {
		return err
	}
	clashSecret := hex.EncodeToString(secretBytes)
	cfg, err := buildSingBoxConfig(country.Servers, clashSecret)
	if err != nil {
		return err
	}
	dir := filepath.Join(os.TempDir(), "Mardin")
	os.MkdirAll(dir, 0o700)
	cfgPath := filepath.Join(dir, "config.json")
	if err := os.WriteFile(cfgPath, cfg, 0o600); err != nil {
		return err
	}
	// The VPN core is the open-source sing-box binary shipped next to
	// Mardin.exe (see THIRD_PARTY_NOTICES.md); the app starts it with
	// the generated config file above
	// (written 0600 in the temp folder).
	// Only the core shipped next to Mardin.exe: never a PATH lookup,
	// so a planted sing-box.exe elsewhere cannot be executed instead.
	core := filepath.Join(exeDir(), "sing-box.exe")
	if _, err := os.Stat(core); err != nil {
		return fmt.Errorf("sing-box.exe not found next to Mardin.exe")
	}
	cmd := exec.Command(core, "run", "-c", cfgPath)
	hideWindow(cmd)
	cmd.Dir = exeDir()
	stdout, _ := cmd.StdoutPipe()
	stderr, _ := cmd.StderrPipe()
	if err := cmd.Start(); err != nil {
		return err
	}
	st.mu.Lock()
	st.cmd = cmd
	st.logTail = nil
	st.mu.Unlock()
	collect := func(r io.Reader) {
		sc := bufio.NewScanner(r)
		sc.Buffer(make([]byte, 64*1024), 1024*1024)
		for sc.Scan() {
			st.mu.Lock()
			st.logTail = append(st.logTail, sc.Text())
			if len(st.logTail) > 30 {
				st.logTail = st.logTail[len(st.logTail)-30:]
			}
			st.mu.Unlock()
		}
	}
	go collect(stdout)
	go collect(stderr)
	done := make(chan error, 1)
	go func() { done <- cmd.Wait() }()
	select {
	case err := <-done:
		st.mu.Lock()
		tail := strings.Join(st.logTail, "\n")
		st.cmd = nil
		st.mu.Unlock()
		if tail == "" && err != nil {
			tail = err.Error()
		}
		return fmt.Errorf("sing-box stopped: %s", tail)
	case <-time.After(2500 * time.Millisecond):
	}
	st.mu.Lock()
	st.connected = true
	st.clashSecret = clashSecret
	st.countryIdx = idx
	st.since = time.Now()
	st.up, st.down, st.totalUp, st.totalDown = 0, 0, 0, 0
	st.trafficStop = make(chan struct{})
	stop := st.trafficStop
	st.mu.Unlock()
	go trafficLoop(stop)
	go func() {
		<-done
		st.mu.Lock()
		if st.cmd == cmd {
			st.connected = false
			st.cmd = nil
			st.up, st.down = 0, 0
		}
		st.mu.Unlock()
	}()
	if len(country.Servers) > 0 {
		go func() {
			p := pingServer(country.Servers[0])
			st.mu.Lock()
			st.pingMs = p
			st.mu.Unlock()
		}()
	}
	return nil
}

func disconnect() {
	st.mu.Lock()
	cmd := st.cmd
	if st.trafficStop != nil {
		close(st.trafficStop)
		st.trafficStop = nil
	}
	st.connected = false
	st.cmd = nil
	st.up, st.down = 0, 0
	st.mu.Unlock()
	if cmd != nil && cmd.Process != nil {
		cmd.Process.Kill()
	}
}

func trafficLoop(stop chan struct{}) {
	for {
		select {
		case <-stop:
			return
		default:
		}
		client := &http.Client{Timeout: 0}
		// Live up/down counters from the local core (127.0.0.1 only,
		// random per-session secret: other local apps cannot read or
		// control the core API).
		req, _ := http.NewRequest("GET", "http://127.0.0.1:19090/traffic", nil)
		st.mu.Lock()
		req.Header.Set("Authorization", "Bearer "+st.clashSecret)
		st.mu.Unlock()
		resp, err := client.Do(req)
		if err != nil {
			select {
			case <-stop:
				return
			case <-time.After(time.Second):
			}
			continue
		}
		sc := bufio.NewScanner(resp.Body)
		for sc.Scan() {
			select {
			case <-stop:
				resp.Body.Close()
				return
			default:
			}
			var t struct {
				Up   int64 `json:"up"`
				Down int64 `json:"down"`
			}
			if json.Unmarshal(sc.Bytes(), &t) == nil {
				st.mu.Lock()
				st.up, st.down = t.Up, t.Down
				st.totalUp += t.Up
				st.totalDown += t.Down
				st.mu.Unlock()
			}
		}
		resp.Body.Close()
	}
}

// localAPIToken is a random per-run secret injected only into the
// embedded UI page. Binding to 127.0.0.1 alone is not authentication:
// any local app or website could otherwise POST to /api/connect.
// Every /api/ call must present this token, a loopback Host, and a
// same-origin Origin when the browser sends one (anti-CSRF/rebinding).
var localAPIToken string

func guard(method string, next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		host, _, err := net.SplitHostPort(r.Host)
		if err != nil || (host != "127.0.0.1" && host != "::1") {
			http.Error(w, "forbidden", http.StatusForbidden)
			return
		}
		if origin := r.Header.Get("Origin"); origin != "" && origin != "http://"+r.Host {
			http.Error(w, "forbidden", http.StatusForbidden)
			return
		}
		if r.Method != method {
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if strings.HasPrefix(r.URL.Path, "/api/") {
			got := r.Header.Get("X-Mardin-Token")
			if subtle.ConstantTimeCompare([]byte(got), []byte(localAPIToken)) != 1 {
				http.Error(w, "forbidden", http.StatusForbidden)
				return
			}
			if r.Body != nil {
				r.Body = http.MaxBytesReader(w, r.Body, 16*1024)
			}
		}
		next(w, r)
	}
}

func writeJSON(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	json.NewEncoder(w).Encode(v)
}

func main() {
	if !isAdmin() {
		if relaunchElevated() {
			return
		}
		// continue anyway; TUN will fail with a clear log if not elevated
	}
	go fetchCountries()
	tokenBytes := make([]byte, 32)
	if _, err := rand.Read(tokenBytes); err != nil {
		fmt.Println(err)
		os.Exit(1)
	}
	localAPIToken = hex.EncodeToString(tokenBytes)
	mux := http.NewServeMux()
	mux.HandleFunc("/", guard("GET", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		io.WriteString(w, strings.Replace(indexHTML, "__MARDIN_TOKEN__", localAPIToken, 1))
	}))
	mux.HandleFunc("/icon.png", guard("GET", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "image/png")
		w.Header().Set("Cache-Control", "max-age=86400")
		w.Write(iconPNG)
	}))
	mux.HandleFunc("/api/channel", guard("GET", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, map[string]any{"url": fetchChannelURL()})
	}))
	mux.HandleFunc("/api/state", guard("GET", func(w http.ResponseWriter, r *http.Request) {
		st.mu.Lock()
		defer st.mu.Unlock()
		secs := 0
		if st.connected {
			secs = int(time.Since(st.since).Seconds())
		}
		writeJSON(w, map[string]any{
			"countries": st.countries, "connected": st.connected,
			"countryIdx": st.countryIdx, "seconds": secs,
			"up": st.up, "down": st.down, "totalUp": st.totalUp, "totalDown": st.totalDown,
			"pingMs": st.pingMs, "admin": isAdmin(),
		})
	}))
	mux.HandleFunc("/api/refresh", guard("POST", func(w http.ResponseWriter, r *http.Request) {
		err := fetchCountries()
		if err != nil {
			writeJSON(w, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, map[string]any{"ok": true})
	}))
	mux.HandleFunc("/api/connect", guard("POST", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Index int `json:"index"`
		}
		json.NewDecoder(r.Body).Decode(&req)
		if err := connect(req.Index); err != nil {
			writeJSON(w, map[string]any{"ok": false, "error": err.Error()})
			return
		}
		writeJSON(w, map[string]any{"ok": true})
	}))
	mux.HandleFunc("/api/disconnect", guard("POST", func(w http.ResponseWriter, r *http.Request) {
		disconnect()
		writeJSON(w, map[string]any{"ok": true})
	}))
	mux.HandleFunc("/api/ping", guard("POST", func(w http.ResponseWriter, r *http.Request) {
		st.mu.Lock()
		countries := st.countries
		st.mu.Unlock()
		pings := make([]int, len(countries))
		var wg sync.WaitGroup
		for i, c := range countries {
			wg.Add(1)
			go func(i int, c Country) {
				defer wg.Done()
				if len(c.Servers) > 0 {
					pings[i] = pingServer(c.Servers[0])
				} else {
					pings[i] = -1
				}
			}(i, c)
		}
		wg.Wait()
		writeJSON(w, map[string]any{"pings": pings})
	}))
	// Open an external link (Telegram channel) in the default browser/app.
	// window.open is unreliable inside WebView2, so the UI asks us instead.
	mux.HandleFunc("/api/open-url", guard("POST", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			URL string `json:"url"`
		}
		json.NewDecoder(r.Body).Decode(&req)
		u, err := neturl.Parse(req.URL)
		if err != nil || u.Scheme != "https" || u.Host == "" {
			writeJSON(w, map[string]any{"ok": false, "error": "bad url"})
			return
		}
		openExternal(u.String())
		writeJSON(w, map[string]any{"ok": true})
	}))
	mux.HandleFunc("/api/quit", guard("POST", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, map[string]any{"ok": true})
		go func() {
			disconnect()
			time.Sleep(300 * time.Millisecond)
			os.Exit(0)
		}()
	}))
	// Local UI server: bound to 127.0.0.1 only (this machine), shown in
	// the native WebView2 window; it is not reachable from the network.
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		fmt.Println(err)
		os.Exit(1)
	}
	url := "http://" + ln.Addr().String() + "/"
	go http.Serve(ln, mux)
	// Native WebView2 window (no browser); blocks until closed.
	runWindow(url)
	disconnect()
}
