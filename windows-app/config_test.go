package main

import (
	"encoding/base64"
	"encoding/json"
	"strings"
	"testing"
)

func TestParseAndBuild(t *testing.T) {
	vmess := "vmess://" + base64.StdEncoding.EncodeToString([]byte(
		`{"add":"vm.example.com","port":"443","id":"11111111-2222-3333-4444-555555555555","net":"ws","host":"cdn.example.com","path":"/ws","tls":"tls","sni":"sni.example.com"}`))
	text := "# 🇸🇪 سوئد | Sweden\n" +
		"hysteria2://secretpass@hy.example.com:443?sni=hy.example.com&obfs=salamander&obfs-password=obfspass#Sweden-1\n" +
		"# 🇩🇪 آلمان | Germany\n" +
		"vless://11111111-2222-3333-4444-555555555555@de.example.com:443?security=reality&sni=www.microsoft.com&fp=chrome&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&sid=abcd&type=tcp#DE\n" +
		"trojan://pw@tr.example.com:443?sni=tr.example.com#TR\n" +
		"# 🇳🇱 هلند | Netherlands\n" +
		"ss://" + base64.RawURLEncoding.EncodeToString([]byte("aes-256-gcm:sspass")) + "@nl.example.com:8388#NL\n" +
		vmess + "\n"
	countries := parseConfigText(text)
	if len(countries) != 3 {
		t.Fatalf("countries=%d %+v", len(countries), countries)
	}
	if countries[0].Flag != "🇸🇪" || !strings.Contains(countries[0].Label, "Sweden") {
		t.Fatalf("first=%+v", countries[0])
	}
	for _, c := range countries {
		cfg, err := buildSingBoxConfig(c.Servers)
		if err != nil {
			t.Fatalf("%s: %v", c.Label, err)
		}
		var m map[string]any
		if err := json.Unmarshal(cfg, &m); err != nil {
			t.Fatal(err)
		}
		if m["inbounds"] == nil || m["outbounds"] == nil {
			t.Fatalf("bad cfg %s", cfg)
		}
	}
	// hysteria2 obfs preserved
	cfg, _ := buildSingBoxConfig(countries[0].Servers)
	if !strings.Contains(string(cfg), "salamander") {
		t.Fatal("obfs missing")
	}
}
