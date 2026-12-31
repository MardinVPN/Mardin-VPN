package main

import "testing"

func TestParseAboutURL(t *testing.T) {
	cases := map[string]string{
		"# channel\n\nhttps://t.me/Example\n":  "https://t.me/Example",
		"  https://t.me/Spaced  \n# comment\n": "https://t.me/Spaced",
		"http://t.me/Old\n":                    "http://t.me/Old",
		"# only comments\n\n":                  "",
		"not a url\nhttps://t.me/Later\n":      "",
		"":                                     "",
	}
	for in, want := range cases {
		if got := parseAboutURL(in); got != want {
			t.Errorf("parseAboutURL(%q) = %q, want %q", in, got, want)
		}
	}
	if len(iconPNG) == 0 {
		t.Fatal("embedded icon.png is empty")
	}
}
