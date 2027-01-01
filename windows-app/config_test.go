package main

import (
	"encoding/base64"
	"encoding/json"
	"strings"
	"testing"
)

// All credentials below are obviously fake placeholders for parser tests
// on example.com hosts; they are not real secrets and cannot connect.
func TestParseAndBuild(t *testing.T) {
	vmess := "vmess://" + base64.StdEncoding.EncodeToString([]byte(
		`{"add":"vm.example.com","port":"443","id":"00000000-0000-0000-0000-000000000000","net":"ws","host":"cdn.example.com","path":"/ws","tls":"tls","sni":"sni.example.com"}`))
	text := "# 🇸🇪 سوئد | Sweden\n" +
		"hysteria2://NOT_A_REAL_PASSWORD@hy.example.com:443?sni=hy.example.com&obfs=salamander&obfs-password=NOT_A_REAL_OBFS_PASSWORD#Sweden-1\n" +
		"# 🇩🇪 آلمان | Germany\n" +
		"vless://00000000-0000-0000-0000-000000000000@de.example.com:443?security=reality&sni=www.microsoft.com&fp=chrome&pbk=NOT_A_REAL_PUBLIC_KEY&sid=example&type=tcp#DE\n" +
		"trojan://NOT_A_REAL_PASSWORD@tr.example.com:443?sni=tr.example.com#TR\n" +
		"# 🇳🇱 هلند | Netherlands\n" +
		"ss://" + base64.RawURLEncoding.EncodeToString([]byte("aes-256-gcm:NOT_A_REAL_PASSWORD")) + "@nl.example.com:8388#NL\n" +
		vmess + "\n"
	countries := parseConfigText(text)
	if len(countries) != 3 {
		t.Fatalf("countries=%d %+v", len(countries), countries)
	}
	if countries[0].Flag != "🇸🇪" || !strings.Contains(countries[0].Label, "Sweden") {
		t.Fatalf("first=%+v", countries[0])
	}
	for _, c := range countries {
		cfg, err := buildSingBoxConfig(c.Servers, "test-secret")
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
	cfg, _ := buildSingBoxConfig(countries[0].Servers, "test-secret")
	if !strings.Contains(string(cfg), "salamander") {
		t.Fatal("obfs missing")
	}
}
