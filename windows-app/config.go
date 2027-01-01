package main

import (
	"encoding/base64"
	"encoding/json"
	"fmt"
	"net/url"
	"strconv"
	"strings"
)

type Server struct {
	Protocol string `json:"protocol"`
	Host     string `json:"host"`
	Port     int    `json:"port"`
	Raw      string `json:"-"`
	Premium  bool   `json:"premium"`
}

type Country struct {
	Label   string   `json:"label"`
	Flag    string   `json:"flag"`
	Premium bool     `json:"premium"`
	Servers []Server `json:"servers"`
}

func flagOf(s string) string {
	r := []rune(s)
	for i := 0; i+1 < len(r); i++ {
		if r[i] >= 0x1F1E6 && r[i] <= 0x1F1FF && r[i+1] >= 0x1F1E6 && r[i+1] <= 0x1F1FF {
			return string(r[i : i+2])
		}
	}
	return ""
}

func parseConfigText(text string) []Country {
	body := strings.TrimSpace(text)
	if !strings.Contains(body, "://") {
		if dec, err := base64.StdEncoding.DecodeString(strings.Join(strings.Fields(body), "")); err == nil {
			body = string(dec)
		}
	}
	var countries []Country
	pendingPremium := false
	for _, raw := range strings.Split(body, "\n") {
		line := strings.TrimSpace(raw)
		if line == "" {
			continue
		}
		if strings.HasPrefix(line, "#") {
			header := strings.TrimSpace(strings.TrimLeft(line, "#"))
			if strings.EqualFold(header, "premium") || header == "⭐" || header == "👑" {
				pendingPremium = true
				continue
			}
			flag := flagOf(header)
			if flag == "" && !strings.Contains(header, "|") {
				continue
			}
			label := strings.ReplaceAll(header, flag, "")
			label = strings.NewReplacer("⭐", "", "👑", "").Replace(label)
			label = strings.Trim(strings.TrimSpace(label), "|")
			label = strings.TrimSpace(label)
			if label == "" {
				continue
			}
			prem := pendingPremium || strings.Contains(header, "⭐") || strings.Contains(header, "👑") ||
				strings.Contains(strings.ToLower(header), "premium") || strings.Contains(header, "ویژه")
			countries = append(countries, Country{Label: label, Flag: flag, Premium: prem})
			pendingPremium = false
			continue
		}
		srv, ok := parseLink(line)
		if !ok {
			continue
		}
		if len(countries) == 0 {
			countries = append(countries, Country{Label: "سرور", Flag: "🌐"})
		}
		c := &countries[len(countries)-1]
		srv.Premium = c.Premium
		c.Servers = append(c.Servers, srv)
	}
	out := countries[:0]
	for _, c := range countries {
		if len(c.Servers) > 0 {
			out = append(out, c)
		}
	}
	return out
}

func parseLink(link string) (Server, bool) {
	scheme := strings.ToLower(strings.SplitN(link, "://", 2)[0])
	switch scheme {
	case "vless", "vmess", "trojan", "ss", "hysteria2", "hy2":
	default:
		return Server{}, false
	}
	u, err := url.Parse(link)
	if err != nil {
		return Server{}, false
	}
	host := u.Hostname()
	port, _ := strconv.Atoi(u.Port())
	if port == 0 {
		port = 443
	}
	if scheme == "vmess" && host == "" {
		if m, err := vmessJSON(link); err == nil {
			host, _ = m["add"].(string)
			switch p := m["port"].(type) {
			case string:
				port, _ = strconv.Atoi(p)
			case float64:
				port = int(p)
			}
			if port == 0 {
				port = 443
			}
		}
	}
	if host == "" {
		return Server{}, false
	}
	return Server{Protocol: scheme, Host: host, Port: port, Raw: link}, true
}

func b64decode(s string) ([]byte, error) {
	s = strings.TrimSpace(s)
	for _, enc := range []*base64.Encoding{base64.StdEncoding, base64.RawStdEncoding, base64.URLEncoding, base64.RawURLEncoding} {
		if b, err := enc.DecodeString(s); err == nil {
			return b, nil
		}
	}
	return nil, fmt.Errorf("bad base64")
}

func vmessJSON(link string) (map[string]any, error) {
	b, err := b64decode(strings.TrimPrefix(link, "vmess://"))
	if err != nil {
		return nil, err
	}
	var m map[string]any
	return m, json.Unmarshal(b, &m)
}

func str(m map[string]any, k string) string {
	if v, ok := m[k].(string); ok {
		return v
	}
	if v, ok := m[k].(float64); ok {
		return strconv.Itoa(int(v))
	}
	return ""
}

func tlsObj(q url.Values, host string) map[string]any {
	sec := q.Get("security")
	if sec == "" || sec == "none" {
		return nil
	}
	sni := q.Get("sni")
	if sni == "" {
		sni = q.Get("peer")
	}
	if sni == "" {
		sni = host
	}
	t := map[string]any{"enabled": true, "server_name": sni}
	if fp := q.Get("fp"); fp != "" {
		t["utls"] = map[string]any{"enabled": true, "fingerprint": fp}
	}
	if sec == "reality" {
		t["reality"] = map[string]any{"enabled": true, "public_key": q.Get("pbk"), "short_id": q.Get("sid")}
	}
	if alpn := q.Get("alpn"); alpn != "" {
		t["alpn"] = strings.Split(alpn, ",")
	}
	return t
}

func transportObj(q url.Values, host string) (map[string]any, error) {
	switch q.Get("type") {
	case "", "tcp", "raw", "none":
		return nil, nil
	case "ws":
		p := q.Get("path")
		if p == "" {
			p = "/"
		}
		h := q.Get("host")
		if h == "" {
			h = host
		}
		return map[string]any{"type": "ws", "path": p, "headers": map[string]any{"Host": h}}, nil
	case "grpc":
		sn := q.Get("serviceName")
		if sn == "" {
			sn = strings.Trim(q.Get("path"), "/")
		}
		return map[string]any{"type": "grpc", "service_name": sn}, nil
	case "httpupgrade":
		h := q.Get("host")
		if h == "" {
			h = host
		}
		p := q.Get("path")
		if p == "" {
			p = "/"
		}
		return map[string]any{"type": "httpupgrade", "host": h, "path": p}, nil
	case "http", "h2":
		h := q.Get("host")
		if h == "" {
			h = host
		}
		p := q.Get("path")
		if p == "" {
			p = "/"
		}
		return map[string]any{"type": "http", "host": []string{h}, "path": p}, nil
	case "quic":
		return map[string]any{"type": "quic"}, nil
	}
	return nil, fmt.Errorf("unsupported transport %s", q.Get("type"))
}

func outbound(s Server, tag string) (map[string]any, error) {
	u, err := url.Parse(s.Raw)
	if err != nil {
		return nil, err
	}
	q := u.Query()
	if q.Get("allowInsecure") == "1" || q.Get("insecure") == "1" {
		// Rejected outright, never silently honored or downgraded to
		// plaintext: TLS certificate verification always stays on.
		return nil, fmt.Errorf("insecure TLS config rejected")
	}
	user := ""
	if u.User != nil {
		user = u.User.Username()
		if pw, ok := u.User.Password(); ok {
			user += ":" + pw
		}
	}
	out := map[string]any{"tag": tag, "server": s.Host, "server_port": s.Port}
	addTLS := func(qq url.Values) {
		if t := tlsObj(qq, s.Host); t != nil {
			out["tls"] = t
		}
	}
	addTransport := func(qq url.Values) error {
		tr, err := transportObj(qq, s.Host)
		if err != nil {
			return err
		}
		if tr != nil {
			out["transport"] = tr
		}
		return nil
	}
	switch s.Protocol {
	case "vless":
		out["type"] = "vless"
		out["uuid"] = user
		if f := q.Get("flow"); f != "" {
			out["flow"] = f
		}
		addTLS(q)
		if err := addTransport(q); err != nil {
			return nil, err
		}
	case "trojan":
		out["type"] = "trojan"
		out["password"] = user
		if q.Get("security") == "" {
			q.Set("security", "tls")
		}
		addTLS(q)
		if err := addTransport(q); err != nil {
			return nil, err
		}
	case "ss":
		ui := user
		if !strings.Contains(ui, ":") {
			b, err := b64decode(ui)
			if err != nil {
				return nil, err
			}
			ui = string(b)
		}
		parts := strings.SplitN(ui, ":", 2)
		if len(parts) != 2 {
			return nil, fmt.Errorf("bad ss userinfo")
		}
		out["type"] = "shadowsocks"
		out["method"] = parts[0]
		out["password"] = parts[1]
		if plugin := q.Get("plugin"); plugin != "" {
			pp := strings.Split(plugin, ";")
			out["plugin"] = pp[0]
			if len(pp) > 1 {
				out["plugin_opts"] = strings.Join(pp[1:], ";")
			}
		}
	case "hysteria2", "hy2":
		out["type"] = "hysteria2"
		out["password"] = user
		if v, err := strconv.Atoi(q.Get("up")); err == nil {
			out["up_mbps"] = v
		}
		if v, err := strconv.Atoi(q.Get("down")); err == nil {
			out["down_mbps"] = v
		}
		if mp := q.Get("mport"); mp != "" {
			var ports []string
			for _, p := range strings.Split(mp, ",") {
				ports = append(ports, strings.TrimSpace(p))
			}
			out["server_ports"] = ports
		}
		if obfs := q.Get("obfs"); obfs != "" {
			out["obfs"] = map[string]any{"type": obfs, "password": q.Get("obfs-password")}
		}
		q.Set("security", "tls")
		addTLS(q)
		if t, ok := out["tls"].(map[string]any); ok {
			t["alpn"] = []string{"h3"}
		}
	case "vmess":
		m, err := vmessJSON(s.Raw)
		if err != nil {
			return nil, err
		}
		out["type"] = "vmess"
		out["server"] = str(m, "add")
		p, _ := strconv.Atoi(str(m, "port"))
		if p == 0 {
			p = 443
		}
		out["server_port"] = p
		out["uuid"] = str(m, "id")
		sec := str(m, "scy")
		if sec == "" {
			sec = "auto"
		}
		out["security"] = sec
		aid, _ := strconv.Atoi(str(m, "aid"))
		out["alter_id"] = aid
		vq := url.Values{}
		net := str(m, "net")
		if net == "" {
			net = "tcp"
		}
		vq.Set("type", net)
		if h := str(m, "host"); h != "" {
			vq.Set("host", h)
		}
		if pth := str(m, "path"); pth != "" {
			vq.Set("path", pth)
		}
		if str(m, "tls") == "tls" {
			vq.Set("security", "tls")
			if sni := str(m, "sni"); sni != "" {
				vq.Set("sni", sni)
			}
		}
		addTLS(vq)
		if err := addTransport(vq); err != nil {
			return nil, err
		}
	default:
		return nil, fmt.Errorf("unsupported protocol %s", s.Protocol)
	}
	return out, nil
}

// buildSingBoxConfig: TUN inbound (Windows, needs admin + wintun.dll next to sing-box.exe).
// Network notes (see PRIVACY.md): DNS uses Cloudflare DoH (1.1.1.1)
// through the tunnel, the core urltests generate_204 through the tunnel
// to pick a live server, and clash_api listens on 127.0.0.1 only for
// live speed counters. A share link with allowInsecure=1/insecure=1
// is rejected; TLS verification is never disabled silently.
func buildSingBoxConfig(servers []Server, clashSecret string) ([]byte, error) {
	var outbounds []any
	var tags []string
	for i, s := range servers {
		tag := fmt.Sprintf("proxy-%d", i)
		ob, err := outbound(s, tag)
		if err != nil {
			continue
		}
		outbounds = append(outbounds, ob)
		tags = append(tags, tag)
	}
	if len(tags) == 0 {
		return nil, fmt.Errorf("no usable server")
	}
	final := tags[0]
	if len(tags) > 1 {
		outbounds = append(outbounds, map[string]any{
			"type": "urltest", "tag": "auto", "outbounds": tags,
			"url": "https://www.gstatic.com/generate_204", "interval": "3m", "tolerance": 50,
		})
		final = "auto"
	}
	outbounds = append(outbounds, map[string]any{"type": "direct", "tag": "direct"})
	cfg := map[string]any{
		"log": map[string]any{"level": "warn", "timestamp": true},
		"dns": map[string]any{
			"servers": []any{
				map[string]any{"type": "https", "tag": "remote", "server": "1.1.1.1", "detour": final,
					"tls": map[string]any{"server_name": "cloudflare-dns.com"}},
				map[string]any{"type": "local", "tag": "local"},
			},
			"final": "remote", "strategy": "prefer_ipv4",
		},
		"inbounds": []any{
			map[string]any{"type": "tun", "tag": "tun-in",
				"address": []string{"172.19.0.1/30"}, "mtu": 1500,
				"auto_route": true, "strict_route": true, "stack": "gvisor"},
		},
		"outbounds": outbounds,
		"route": map[string]any{
			"rules": []any{
				map[string]any{"action": "sniff"},
				map[string]any{"protocol": "dns", "action": "hijack-dns"},
				map[string]any{"ip_is_private": true, "outbound": "direct"},
			},
			"final": final, "auto_detect_interface": true, "default_domain_resolver": "local",
		},
		"experimental": map[string]any{
			"cache_file": map[string]any{"enabled": true},
			"clash_api":  map[string]any{"external_controller": "127.0.0.1:19090", "secret": clashSecret},
		},
	}
	return json.MarshalIndent(cfg, "", "  ")
}
