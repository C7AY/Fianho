package main

import (
	"crypto/rand"
	"crypto/subtle"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"html/template"
	"io/fs"
	"log"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"sort"
	"strconv"
	"strings"
	"sync"
	"time"
)

const (
	configFileName = "config.json"
	udpPort        = 9999
	serviceID      = "lan_music_sync"
)

const fianhoSVG = `<svg width="512" height="512" viewBox="0 0 512 512" fill="none" xmlns="http://www.w3.org/2000/svg">
<rect width="512" height="512" rx="146" fill="#1E1E1E"/>
<path d="M241.767 86.3325C241.777 80.3635 247.361 74.4895 253.047 73.2585C255.51 72.7245 258.035 73.1735 260.52 73.2345C279.049 73.6915 296.791 77.3305 314.386 82.9175C358.11 96.8035 396.394 130.255 417.57 170.688C423.483 181.979 427.897 193.899 431.624 206.061C435.664 219.242 437.116 232.7 438.409 246.355C439.079 253.425 439.898 261.059 434.582 266.723C427.488 274.281 414.668 270.282 411.211 261.231C409.419 256.54 409.848 250.847 409.502 245.893C409.025 239.052 408.277 232.077 406.839 225.364C401.043 198.301 388.432 173.275 369.8 152.769C345.288 125.793 312.332 109.023 276.418 103.675C271.071 102.878 265.637 102.573 260.247 102.229C257.176 102.034 253.772 102.191 250.851 101.116C244.792 98.8855 241.758 92.4465 241.767 86.3325Z" fill="#6CCCE8"/>
<path d="M107.996 125.334C108.675 112.871 121.393 104.69 133.022 109.261C140.376 112.152 145.05 119.442 144.62 127.33C143.941 139.794 131.222 147.975 119.594 143.404C112.24 140.513 107.566 133.223 107.996 125.334Z" fill="#6CCCE8"/>
<path d="M153.229 252.333C154.402 212.813 180.953 176.057 217.199 161.252C226.753 157.351 248.076 151.556 258.098 153.845C261.456 154.612 265.091 157.209 266.429 160.455C268.797 166.2 265.261 173.274 259.648 175.475C256.292 176.792 252.312 176.448 248.776 176.864C242.98 177.547 237.26 178.611 231.676 180.319C202.056 189.38 177.923 218.751 176.421 249.962C176.079 257.084 176.048 264.627 177.424 271.641C182.012 295.037 197.864 315.633 218.539 327.174C226.883 331.83 236.802 334.678 246.252 335.902C250.946 336.511 255.776 336.351 260.31 337.906C264.928 339.489 267.312 343.927 267.115 348.66C266.924 353.255 263.023 358.083 258.569 359.129C256.215 359.682 253.243 359.385 250.837 359.263C236.036 358.509 220.916 354.508 207.889 347.33C173.051 328.136 152.042 292.323 153.229 252.333Z" fill="#6CCCE8"/>
<path d="M208.494 257.333C208.494 251.2 213.312 247.238 217.288 243.171C225.85 234.414 234.49 225.709 243.274 217.174C247.646 212.926 250.864 208.292 257.522 209.296C259.307 209.566 261.103 210.269 262.588 211.293C265.364 213.205 267.642 215.954 270.019 218.331C275.267 223.579 280.366 228.949 285.615 234.198L296.048 244.631C297.882 246.465 300.119 248.25 301.509 250.458C302.618 252.218 303.254 254.283 303.246 256.367C303.224 262.151 298.331 266.023 294.568 269.786L268.573 295.781C264.408 299.946 260.49 304.711 253.949 303.655C252.31 303.391 250.769 302.669 249.433 301.692C246.729 299.714 244.449 296.919 242.084 294.554C236.837 289.307 231.67 283.987 226.425 278.742L215.107 267.424C213.406 265.723 211.234 264.048 209.9 262.041C208.977 260.652 208.494 259.003 208.494 257.333Z" fill="#6CCCE8"/>
<path d="M73.1178 256.334C73.9798 242.399 92.5088 236.653 99.5358 249.628C103.136 256.275 101.817 264.118 102.542 271.409C103.265 278.676 104.539 285.971 106.237 293.07C113.063 321.603 127.994 346.851 148.953 367.261C170.662 388.4 195.796 401.248 225.317 407.797C232.196 409.323 239.345 409.983 246.369 410.435C251.079 410.738 256.501 410.426 260.976 412.058C269.548 415.184 273.158 427.212 266.788 434.114C265.383 435.637 263.814 437.451 261.912 438.352C257.991 440.21 248.577 439.232 244.062 438.97C225.502 437.893 207.497 433.859 190.195 427.068C130.368 403.587 86.4818 350.831 75.9898 287.15C74.3868 277.42 72.5078 266.192 73.1178 256.334Z" fill="#6CCCE8"/>
<path d="M374.012 385.336C374.441 380.039 378.218 375.605 383.381 374.345C391.546 372.353 399.28 378.959 398.602 387.328C398.173 392.624 394.397 397.059 389.234 398.318C381.069 400.31 373.334 393.704 374.012 385.336Z" fill="#6CCCE8"/>
</svg>`

var allowedAudioExts = map[string]bool{
	".mp3":  true,
	".flac": true,
	".m4a":  true,
	".wav":  true,
	".ogg":  true,
}

type Config struct {
	MusicDir string `json:"music_dir"`
	HTTPPort int    `json:"http_port"`
	PIN      string `json:"pin"`
}

type DiscoveryPacket struct {
	Service  string `json:"service"`
	HTTPPort int    `json:"http_port"`
}

type HandshakeRequest struct {
	PIN string `json:"pin"`
}

type HandshakeResponse struct {
	Status  string `json:"status"`
	Token   string `json:"token"`
	Service string `json:"service"`
}

type TrackManifestItem struct {
	RelativePath string `json:"relative_path"`
	Size         int64  `json:"size"`
	ModTime      int64  `json:"mod_time"`
}

type DirEntryItem struct {
	Name string `json:"name"`
	Path string `json:"path"`
}

type DirsResponse struct {
	CurrentPath string         `json:"current_path"`
	ParentPath  string         `json:"parent_path"`
	CanGoUp     bool           `json:"can_go_up"`
	Drives      []string       `json:"drives"`
	QuickLinks  []DirEntryItem `json:"quick_links"`
	Dirs        []DirEntryItem `json:"dirs"`
	Error       string         `json:"error,omitempty"`
}

type AppState struct {
	mu          sync.RWMutex
	cfg         Config
	startupPort int
	tokens      map[string]time.Time
}

func main() {
	cfg, createdNew, err := loadOrCreateConfig(configFileName)
	if err != nil {
		log.Fatalf("Ошибка инициализации конфигурации: %v", err)
	}

	state := &AppState{
		cfg:         cfg,
		startupPort: cfg.HTTPPort,
		tokens:      make(map[string]time.Time),
	}

	go state.runUDPBroadcaster()

	mux := http.NewServeMux()
	mux.HandleFunc("/icon.svg", handleIconSVG)
	mux.HandleFunc("/ui", state.handleUI)
	mux.HandleFunc("/ui/save", state.handleUISave)
	mux.HandleFunc("/ui/dirs", state.handleUIDirs)
	mux.HandleFunc("/handshake", state.handleHandshake)
	mux.HandleFunc("/manifest", state.handleManifest)
	mux.HandleFunc("/file", state.handleFile)
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/" {
			http.Redirect(w, r, "/ui", http.StatusFound)
			return
		}
		http.NotFound(w, r)
	})

	addr := fmt.Sprintf(":%d", state.startupPort)
	uiURL := fmt.Sprintf("http://localhost:%d/ui", state.startupPort)

	log.Printf("=== FIANHO Server (Fish & Hook LAN Sync) ===")
	log.Printf("Веб-интерфейс настроек: %s", uiURL)
	log.Printf("Папка с музыкой: %s", cfg.MusicDir)
	log.Printf("UDP Broadcast порт: %d", udpPort)
	log.Printf("Локальные IP-адреса: %s", strings.Join(getLocalIPv4s(), ", "))

	if createdNew {
		log.Printf("Создан новый %s с настройками по умолчанию. Открываю веб-интерфейс...", configFileName)
		openBrowser(uiURL)
	}

	srv := &http.Server{
		Addr:              addr,
		Handler:           mux,
		ReadHeaderTimeout: 10 * time.Second,
	}

	if err := srv.ListenAndServe(); err != nil {
		log.Fatalf("Ошибка HTTP-сервера: %v", err)
	}
}

func handleIconSVG(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Content-Type", "image/svg+xml; charset=utf-8")
	w.Header().Set("Cache-Control", "public, max-age=86400")
	_, _ = w.Write([]byte(fianhoSVG))
}

func defaultMusicDir() string {
	if home, err := os.UserHomeDir(); err == nil {
		candidate := filepath.Join(home, "Music")
		if info, statErr := os.Stat(candidate); statErr == nil && info.IsDir() {
			return candidate
		}
	}
	cwd, err := os.Getwd()
	if err != nil {
		return "Music"
	}
	return filepath.Join(cwd, "Music")
}

func loadOrCreateConfig(path string) (Config, bool, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		if errors.Is(err, os.ErrNotExist) {
			def := Config{
				MusicDir: defaultMusicDir(),
				HTTPPort: 8080,
				PIN:      "1234",
			}
			_ = os.MkdirAll(def.MusicDir, 0755)
			if saveErr := saveConfig(path, def); saveErr != nil {
				return def, false, saveErr
			}
			return def, true, nil
		}
		return Config{}, false, err
	}

	var cfg Config
	if err := json.Unmarshal(data, &cfg); err != nil {
		return Config{}, false, fmt.Errorf("некорректный JSON в %s: %w", path, err)
	}
	if cfg.HTTPPort <= 0 || cfg.HTTPPort > 65535 {
		cfg.HTTPPort = 8080
	}
	if strings.TrimSpace(cfg.MusicDir) == "" {
		cfg.MusicDir = defaultMusicDir()
	}
	if strings.TrimSpace(cfg.PIN) == "" {
		cfg.PIN = "1234"
	}
	return cfg, false, nil
}

func saveConfig(path string, cfg Config) error {
	raw, err := json.MarshalIndent(cfg, "", "  ")
	if err != nil {
		return err
	}
	tmp := path + ".tmp"
	if err := os.WriteFile(tmp, raw, 0600); err != nil {
		return err
	}
	return os.Rename(tmp, path)
}

func (s *AppState) getConfig() Config {
	s.mu.RLock()
	defer s.mu.RUnlock()
	return s.cfg
}

func (s *AppState) updateConfig(cfg Config) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.cfg = cfg
}

func (s *AppState) runUDPBroadcaster() {
	ticker := time.NewTicker(3 * time.Second)
	defer ticker.Stop()

	sendOnce := func() {
		payload, err := json.Marshal(DiscoveryPacket{
			Service:  serviceID,
			HTTPPort: s.startupPort,
		})
		if err != nil {
			return
		}

		targets := getBroadcastTargets(udpPort)
		for _, target := range targets {
			conn, dialErr := net.DialUDP("udp4", nil, target)
			if dialErr != nil {
				continue
			}
			_, _ = conn.Write(payload)
			_ = conn.Close()
		}
	}

	sendOnce()
	for range ticker.C {
		sendOnce()
	}
}

func getBroadcastTargets(port int) []*net.UDPAddr {
	seen := make(map[string]bool)
	var result []*net.UDPAddr

	addIP := func(ip net.IP) {
		v4 := ip.To4()
		if v4 == nil {
			return
		}
		key := v4.String()
		if seen[key] {
			return
		}
		seen[key] = true
		result = append(result, &net.UDPAddr{IP: v4, Port: port})
	}

	ifaces, err := net.Interfaces()
	if err == nil {
		for _, iface := range ifaces {
			if (iface.Flags&net.FlagUp) == 0 || (iface.Flags&net.FlagLoopback) != 0 {
				continue
			}
			if (iface.Flags & net.FlagBroadcast) == 0 {
				continue
			}
			addrs, addrErr := iface.Addrs()
			if addrErr != nil {
				continue
			}
			for _, addr := range addrs {
				ipNet, ok := addr.(*net.IPNet)
				if !ok {
					continue
				}
				ip4 := ipNet.IP.To4()
				mask := ipNet.Mask
				if ip4 == nil || len(mask) != 4 {
					continue
				}
				bcast := net.IPv4(
					ip4[0]|^mask[0],
					ip4[1]|^mask[1],
					ip4[2]|^mask[2],
					ip4[3]|^mask[3],
				)
				addIP(bcast)
			}
		}
	}

	addIP(net.IPv4bcast)
	return result
}

func getLocalIPv4s() []string {
	var ips []string
	ifaces, err := net.Interfaces()
	if err != nil {
		return ips
	}
	for _, iface := range ifaces {
		if (iface.Flags&net.FlagUp) == 0 || (iface.Flags&net.FlagLoopback) != 0 {
			continue
		}
		addrs, err := iface.Addrs()
		if err != nil {
			continue
		}
		for _, addr := range addrs {
			if ipNet, ok := addr.(*net.IPNet); ok {
				if v4 := ipNet.IP.To4(); v4 != nil {
					ips = append(ips, v4.String())
				}
			}
		}
	}
	return ips
}

func (s *AppState) issueToken() (string, error) {
	buf := make([]byte, 32)
	if _, err := rand.Read(buf); err != nil {
		return "", err
	}
	token := hex.EncodeToString(buf)

	s.mu.Lock()
	defer s.mu.Unlock()
	now := time.Now()
	for k, exp := range s.tokens {
		if exp.Before(now) {
			delete(s.tokens, k)
		}
	}
	s.tokens[token] = now.Add(24 * time.Hour)
	return token, nil
}

func (s *AppState) isAuthorized(r *http.Request) bool {
	auth := r.Header.Get("Authorization")
	const prefix = "Bearer "
	if !strings.HasPrefix(auth, prefix) {
		return false
	}
	token := strings.TrimSpace(strings.TrimPrefix(auth, prefix))
	if token == "" {
		return false
	}

	s.mu.RLock()
	exp, ok := s.tokens[token]
	s.mu.RUnlock()
	return ok && time.Now().Before(exp)
}

func (s *AppState) handleHandshake(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}

	var req HandshakeRequest
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, 4096)).Decode(&req); err != nil {
		writeJSONError(w, http.StatusBadRequest, "invalid json body")
		return
	}

	cfg := s.getConfig()
	if subtle.ConstantTimeCompare([]byte(req.PIN), []byte(cfg.PIN)) != 1 {
		writeJSONError(w, http.StatusUnauthorized, "invalid PIN")
		return
	}

	token, err := s.issueToken()
	if err != nil {
		writeJSONError(w, http.StatusInternalServerError, "failed to generate token")
		return
	}

	log.Printf("Успешный handshake от %s", r.RemoteAddr)
	writeJSON(w, http.StatusOK, HandshakeResponse{
		Status:  "ok",
		Token:   token,
		Service: "fianho",
	})
}

func (s *AppState) handleManifest(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	if !s.isAuthorized(r) {
		writeJSONError(w, http.StatusUnauthorized, "unauthorized")
		return
	}

	cfg := s.getConfig()
	rootAbs, err := filepath.Abs(cfg.MusicDir)
	if err != nil {
		writeJSONError(w, http.StatusInternalServerError, "invalid music directory")
		return
	}

	info, err := os.Stat(rootAbs)
	if err != nil || !info.IsDir() {
		writeJSONError(w, http.StatusBadRequest, "music directory does not exist")
		return
	}

	tracks := make([]TrackManifestItem, 0)
	walkErr := filepath.WalkDir(rootAbs, func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return nil
		}
		if d.IsDir() {
			return nil
		}
		ext := strings.ToLower(filepath.Ext(d.Name()))
		if !allowedAudioExts[ext] {
			return nil
		}
		fileInfo, infoErr := d.Info()
		if infoErr != nil || !fileInfo.Mode().IsRegular() {
			return nil
		}
		rel, relErr := filepath.Rel(rootAbs, path)
		if relErr != nil {
			return nil
		}
		tracks = append(tracks, TrackManifestItem{
			RelativePath: filepath.ToSlash(rel),
			Size:         fileInfo.Size(),
			ModTime:      fileInfo.ModTime().Unix(),
		})
		return nil
	})
	if walkErr != nil {
		writeJSONError(w, http.StatusInternalServerError, "failed to scan music directory")
		return
	}

	writeJSON(w, http.StatusOK, tracks)
}

func (s *AppState) handleFile(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet && r.Method != http.MethodHead {
		writeJSONError(w, http.StatusMethodNotAllowed, "method not allowed")
		return
	}
	if !s.isAuthorized(r) {
		writeJSONError(w, http.StatusUnauthorized, "unauthorized")
		return
	}

	rawRel := r.URL.Query().Get("path")
	if rawRel == "" || strings.ContainsRune(rawRel, '\x00') {
		writeJSONError(w, http.StatusBadRequest, "invalid path parameter")
		return
	}

	cleanRel := filepath.Clean(filepath.FromSlash(rawRel))
	if filepath.IsAbs(cleanRel) || cleanRel == "." || cleanRel == ".." || strings.HasPrefix(cleanRel, ".."+string(filepath.Separator)) {
		writeJSONError(w, http.StatusForbidden, "forbidden path")
		return
	}

	cfg := s.getConfig()
	baseAbs, err := filepath.Abs(cfg.MusicDir)
	if err != nil {
		writeJSONError(w, http.StatusInternalServerError, "invalid music directory")
		return
	}
	targetAbs, err := filepath.Abs(filepath.Join(baseAbs, cleanRel))
	if err != nil {
		writeJSONError(w, http.StatusForbidden, "forbidden path")
		return
	}

	relCheck, err := filepath.Rel(baseAbs, targetAbs)
	if err != nil || relCheck == ".." || strings.HasPrefix(relCheck, ".."+string(filepath.Separator)) || filepath.IsAbs(relCheck) {
		writeJSONError(w, http.StatusForbidden, "path traversal blocked")
		return
	}

	ext := strings.ToLower(filepath.Ext(targetAbs))
	if !allowedAudioExts[ext] {
		writeJSONError(w, http.StatusForbidden, "unsupported file type")
		return
	}

	f, err := os.Open(targetAbs)
	if err != nil {
		if errors.Is(err, os.ErrNotExist) {
			writeJSONError(w, http.StatusNotFound, "file not found")
			return
		}
		writeJSONError(w, http.StatusInternalServerError, "cannot open file")
		return
	}
	defer f.Close()

	info, err := f.Stat()
	if err != nil || !info.Mode().IsRegular() {
		writeJSONError(w, http.StatusNotFound, "not a regular file")
		return
	}

	http.ServeContent(w, r, info.Name(), info.ModTime(), f)
}

func getWindowsDrives() []string {
	if runtime.GOOS != "windows" {
		return []string{"/"}
	}
	var drives []string
	for c := 'C'; c <= 'Z'; c++ {
		root := string(c) + `:\`
		if info, err := os.Stat(root); err == nil && info.IsDir() {
			drives = append(drives, root)
		}
	}
	return drives
}

func getQuickLinks() []DirEntryItem {
	var links []DirEntryItem
	seen := make(map[string]bool)
	add := func(name, p string) {
		if p == "" {
			return
		}
		clean := filepath.Clean(p)
		if seen[clean] {
			return
		}
		if info, err := os.Stat(clean); err == nil && info.IsDir() {
			seen[clean] = true
			links = append(links, DirEntryItem{Name: name, Path: clean})
		}
	}
	if home, err := os.UserHomeDir(); err == nil {
		add("Музыка", filepath.Join(home, "Music"))
		add("Рабочий стол", filepath.Join(home, "Desktop"))
		add("OneDrive · Рабочий стол", filepath.Join(home, "OneDrive", "Рабочий стол"))
		add("OneDrive · Desktop", filepath.Join(home, "OneDrive", "Desktop"))
		add("Загрузки", filepath.Join(home, "Downloads"))
		add("Домашняя папка", home)
	}
	return links
}

func (s *AppState) handleUIDirs(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		writeJSON(w, http.StatusMethodNotAllowed, DirsResponse{Error: "method not allowed"})
		return
	}

	drives := getWindowsDrives()
	quickLinks := getQuickLinks()

	reqPath := strings.TrimSpace(r.URL.Query().Get("path"))
	if reqPath == "" {
		reqPath = s.getConfig().MusicDir
	}

	target := filepath.Clean(reqPath)
	info, err := os.Stat(target)
	if err != nil || !info.IsDir() {
		if home, hErr := os.UserHomeDir(); hErr == nil {
			target = home
		} else if len(drives) > 0 {
			target = drives[0]
		}
	}

	entries, err := os.ReadDir(target)
	if err != nil {
		writeJSON(w, http.StatusOK, DirsResponse{
			CurrentPath: target,
			ParentPath:  filepath.Dir(target),
			CanGoUp:     filepath.Dir(target) != target,
			Drives:      drives,
			QuickLinks:  quickLinks,
			Dirs:        []DirEntryItem{},
			Error:       "Нет доступа к папке: " + err.Error(),
		})
		return
	}

	dirs := make([]DirEntryItem, 0)
	for _, entry := range entries {
		if !entry.IsDir() {
			continue
		}
		name := entry.Name()
		upper := strings.ToUpper(name)
		if upper == "$RECYCLE.BIN" || upper == "SYSTEM VOLUME INFORMATION" || upper == "$WINDOWS.~BT" {
			continue
		}
		dirs = append(dirs, DirEntryItem{
			Name: name,
			Path: filepath.Join(target, name),
		})
	}

	sort.Slice(dirs, func(i, j int) bool {
		return strings.ToLower(dirs[i].Name) < strings.ToLower(dirs[j].Name)
	})

	parent := filepath.Dir(target)
	writeJSON(w, http.StatusOK, DirsResponse{
		CurrentPath: target,
		ParentPath:  parent,
		CanGoUp:     parent != target,
		Drives:      drives,
		QuickLinks:  quickLinks,
		Dirs:        dirs,
	})
}

type uiViewData struct {
	Config      Config
	LocalIPs    string
	UDPPort     int
	RunningPort int
	Saved       bool
	ErrorMsg    string
	NeedRestart bool
}

var uiTmpl = template.Must(template.New("ui").Parse(`<!DOCTYPE html>
<html lang="ru">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>FIANHO — Настройка сервера</title>
  <link rel="icon" type="image/svg+xml" href="/icon.svg" />
  <style>
    :root {
      --bg: #121212;
      --card: #1E1E1E;
      --input-bg: #141414;
      --border: #2E2E2E;
      --text: #F2F5F7;
      --muted: #9BA3A9;
      --accent: #6CCCE8;
      --accent-dark: #09222C;
      --ok: #22c55e;
      --err: #ef4444;
    }
    * { box-sizing: border-box; }
    body {
      margin: 0;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: var(--bg);
      color: var(--text);
      display: flex;
      justify-content: center;
      padding: 40px 16px;
    }
    .card {
      width: 100%;
      max-width: 580px;
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 28px;
      box-shadow: 0 20px 50px rgba(0,0,0,0.45);
    }
    .header {
      display: flex;
      align-items: center;
      gap: 14px;
      margin-bottom: 22px;
    }
    .header img {
      width: 48px;
      height: 48px;
      border-radius: 12px;
      flex-shrink: 0;
    }
    h1 { margin: 0 0 4px; font-size: 24px; letter-spacing: 0.04em; }
    .sub { margin: 0; color: var(--muted); font-size: 13px; }
    .info {
      background: rgba(108, 204, 232, 0.08);
      border: 1px solid rgba(108, 204, 232, 0.28);
      border-radius: 10px;
      padding: 12px 14px;
      font-size: 13px;
      margin-bottom: 20px;
      line-height: 1.55;
    }
    label { display: block; font-size: 13px; color: var(--muted); margin-bottom: 6px; font-weight: 600; }
    .path-row {
      display: flex;
      gap: 8px;
      margin-bottom: 16px;
    }
    .path-row input {
      margin-bottom: 0;
      flex: 1;
    }
    input {
      width: 100%;
      padding: 10px 12px;
      border-radius: 8px;
      border: 1px solid var(--border);
      background: var(--input-bg);
      color: var(--text);
      font-size: 14px;
      margin-bottom: 16px;
    }
    input:focus { outline: none; border-color: var(--accent); }
    .btn-browse {
      width: auto;
      padding: 0 16px;
      border-radius: 8px;
      border: 1px solid var(--accent);
      background: rgba(108, 204, 232, 0.12);
      color: var(--accent);
      font-weight: 600;
      font-size: 14px;
      cursor: pointer;
      white-space: nowrap;
      transition: background 0.15s ease;
    }
    .btn-browse:hover { background: rgba(108, 204, 232, 0.22); }
    .btn-save {
      width: 100%;
      padding: 12px;
      border: none;
      border-radius: 8px;
      background: var(--accent);
      color: var(--accent-dark);
      font-weight: 700;
      font-size: 15px;
      cursor: pointer;
    }
    .btn-save:hover { filter: brightness(1.06); }
    .alert {
      padding: 12px 14px;
      border-radius: 8px;
      font-size: 14px;
      margin-bottom: 18px;
    }
    .alert-ok { background: rgba(34,197,94,0.12); border: 1px solid rgba(34,197,94,0.35); color: #86efac; }
    .alert-err { background: rgba(239,68,68,0.12); border: 1px solid rgba(239,68,68,0.35); color: #fca5a5; }
    code { background: var(--input-bg); padding: 2px 6px; border-radius: 4px; color: var(--accent); }

    /* Модальное окно выбора папки */
    .modal-backdrop {
      display: none;
      position: fixed;
      inset: 0;
      background: rgba(0, 0, 0, 0.72);
      align-items: center;
      justify-content: center;
      padding: 16px;
      z-index: 50;
    }
    .modal-backdrop.open { display: flex; }
    .modal {
      width: 100%;
      max-width: 560px;
      background: var(--card);
      border: 1px solid var(--border);
      border-radius: 14px;
      padding: 20px;
      display: flex;
      flex-direction: column;
      gap: 12px;
      max-height: 85vh;
    }
    .modal-title { font-size: 17px; font-weight: 700; margin: 0; }
    .chips { display: flex; flex-wrap: wrap; gap: 6px; }
    .chip {
      padding: 5px 10px;
      border-radius: 6px;
      border: 1px solid var(--border);
      background: var(--input-bg);
      color: var(--text);
      font-size: 12px;
      cursor: pointer;
    }
    .chip:hover { border-color: var(--accent); color: var(--accent); }
    .chip.active { border-color: var(--accent); background: rgba(108,204,232,0.14); color: var(--accent); }
    .current-bar {
      display: flex;
      align-items: center;
      gap: 8px;
      background: var(--input-bg);
      border: 1px solid var(--border);
      border-radius: 8px;
      padding: 8px 10px;
      font-size: 13px;
      word-break: break-all;
    }
    .current-bar span { flex: 1; color: var(--accent); font-family: monospace; }
    .dir-list {
      border: 1px solid var(--border);
      border-radius: 8px;
      background: var(--input-bg);
      overflow-y: auto;
      min-height: 220px;
      max-height: 320px;
    }
    .dir-item {
      padding: 10px 12px;
      border-bottom: 1px solid #242424;
      cursor: pointer;
      font-size: 14px;
      display: flex;
      align-items: center;
      gap: 8px;
    }
    .dir-item:last-child { border-bottom: none; }
    .dir-item:hover { background: rgba(108, 204, 232, 0.1); }
    .dir-empty { padding: 24px; text-align: center; color: var(--muted); font-size: 13px; }
    .modal-actions { display: flex; justify-content: flex-end; gap: 8px; }
    .btn-cancel {
      padding: 9px 16px;
      border-radius: 8px;
      border: 1px solid var(--border);
      background: transparent;
      color: var(--text);
      cursor: pointer;
    }
    .btn-select {
      padding: 9px 18px;
      border-radius: 8px;
      border: none;
      background: var(--accent);
      color: var(--accent-dark);
      font-weight: 700;
      cursor: pointer;
    }
  </style>
</head>
<body>
  <div class="card">
    <div class="header">
      <img src="/icon.svg" alt="FIANHO" />
      <div>
        <h1>FIANHO</h1>
        <p class="sub">Fish &amp; Hook — локальная LAN-синхронизация музыки (Windows → Android)</p>
      </div>
    </div>

    <div class="info">
      <strong>Статус сети:</strong><br/>
      Локальные IP ПК: <code>{{.LocalIPs}}</code><br/>
      Активный HTTP порт: <code>{{.RunningPort}}</code> | UDP-маяк: <code>{{.UDPPort}}</code>
    </div>

    {{if .Saved}}
      <div class="alert alert-ok">
        Настройки сохранены в <code>config.json</code>.
        {{if .NeedRestart}} Чтобы применить новый HTTP-порт ({{.Config.HTTPPort}}), перезапустите программу.{{end}}
      </div>
    {{end}}

    {{if .ErrorMsg}}
      <div class="alert alert-err" id="errorBox">{{.ErrorMsg}}</div>
    {{else}}
      <div class="alert alert-err" id="errorBox" style="display:none;"></div>
    {{end}}

    <form method="POST" action="/ui/save">
      <label for="music_dir">Локальная папка с музыкой (например, D:\Music)</label>
      <div class="path-row">
        <input id="music_dir" name="music_dir" type="text" value="{{.Config.MusicDir}}" required />
        <button type="button" class="btn-browse" onclick="openFolderModal()">Обзор...</button>
      </div>

      <label for="http_port">HTTP порт сервера</label>
      <input id="http_port" name="http_port" type="number" min="1024" max="65535" value="{{.Config.HTTPPort}}" required />

      <label for="pin">PIN-код для handshake со смартфоном</label>
      <input id="pin" name="pin" type="text" value="{{.Config.PIN}}" required />

      <button type="submit" class="btn-save">Сохранить настройки</button>
    </form>
  </div>

  <div class="modal-backdrop" id="folderModal">
    <div class="modal">
      <p class="modal-title">Выберите папку с музыкой</p>
      <div class="chips" id="quickChips"></div>
      <div class="current-bar">
        <span id="modalCurrentPath">...</span>
        <button type="button" class="chip" id="upBtn" onclick="goUp()">.. Вверх</button>
      </div>
      <div class="alert alert-err" id="modalErr" style="display:none; margin:0;"></div>
      <div class="dir-list" id="dirList"></div>
      <div class="modal-actions">
        <button type="button" class="btn-cancel" onclick="closeFolderModal()">Отмена</button>
        <button type="button" class="btn-select" onclick="confirmFolder()">Выбрать эту папку</button>
      </div>
    </div>
  </div>

  <script>
    let modalPath = '';
    let modalParent = '';

    function openFolderModal() {
      const current = document.getElementById('music_dir').value;
      document.getElementById('folderModal').classList.add('open');
      loadDirs(current);
    }

    function closeFolderModal() {
      document.getElementById('folderModal').classList.remove('open');
    }

    function confirmFolder() {
      if (modalPath) {
        document.getElementById('music_dir').value = modalPath;
      }
      closeFolderModal();
    }

    function goUp() {
      if (modalParent && modalParent !== modalPath) {
        loadDirs(modalParent);
      }
    }

    async function loadDirs(targetPath) {
      const listEl = document.getElementById('dirList');
      const chipsEl = document.getElementById('quickChips');
      const errEl = document.getElementById('modalErr');
      const upBtn = document.getElementById('upBtn');

      errEl.style.display = 'none';
      listEl.innerHTML = '<div class="dir-empty">Загрузка...</div>';

      try {
        const res = await fetch('/ui/dirs?path=' + encodeURIComponent(targetPath || ''));
        const data = await res.json();

        modalPath = data.current_path || '';
        modalParent = data.parent_path || '';
        document.getElementById('modalCurrentPath').textContent = modalPath;
        upBtn.disabled = !data.can_go_up;
        upBtn.style.opacity = data.can_go_up ? '1' : '0.4';

        chipsEl.innerHTML = '';
        (data.drives || []).forEach(d => {
          const b = document.createElement('button');
          b.type = 'button';
          b.className = 'chip' + (modalPath.toUpperCase().startsWith(d.toUpperCase()) ? ' active' : '');
          b.textContent = d;
          b.onclick = () => loadDirs(d);
          chipsEl.appendChild(b);
        });
        (data.quick_links || []).forEach(q => {
          const b = document.createElement('button');
          b.type = 'button';
          b.className = 'chip';
          b.textContent = q.name;
          b.onclick = () => loadDirs(q.path);
          chipsEl.appendChild(b);
        });

        if (data.error) {
          errEl.textContent = data.error;
          errEl.style.display = 'block';
        }

        listEl.innerHTML = '';
        if (!data.dirs || data.dirs.length === 0) {
          listEl.innerHTML = '<div class="dir-empty">В этой папке нет подпапок</div>';
          return;
        }
        data.dirs.forEach(item => {
          const row = document.createElement('div');
          row.className = 'dir-item';
          row.textContent = '📁 ' + item.name;
          row.onclick = () => loadDirs(item.path);
          listEl.appendChild(row);
        });
      } catch (e) {
        errEl.textContent = 'Не удалось загрузить список папок.';
        errEl.style.display = 'block';
        listEl.innerHTML = '';
      }
    }
  </script>
</body>
</html>`))

func (s *AppState) handleUI(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}
	cfg := s.getConfig()
	ips := getLocalIPv4s()
	ipStr := "не найден"
	if len(ips) > 0 {
		ipStr = strings.Join(ips, ", ")
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_ = uiTmpl.Execute(w, uiViewData{
		Config:      cfg,
		LocalIPs:    ipStr,
		UDPPort:     udpPort,
		RunningPort: s.startupPort,
		Saved:       r.URL.Query().Get("saved") == "1",
		NeedRestart: cfg.HTTPPort != s.startupPort,
	})
}

func (s *AppState) handleUISave(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}
	if err := r.ParseForm(); err != nil {
		http.Error(w, "Bad form data", http.StatusBadRequest)
		return
	}

	musicDir := strings.TrimSpace(r.FormValue("music_dir"))
	portStr := strings.TrimSpace(r.FormValue("http_port"))
	pin := strings.TrimSpace(r.FormValue("pin"))

	renderErr := func(msg string) {
		ips := getLocalIPv4s()
		ipStr := "не найден"
		if len(ips) > 0 {
			ipStr = strings.Join(ips, ", ")
		}
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.WriteHeader(http.StatusBadRequest)
		_ = uiTmpl.Execute(w, uiViewData{
			Config: Config{
				MusicDir: musicDir,
				HTTPPort: s.getConfig().HTTPPort,
				PIN:      pin,
			},
			LocalIPs:    ipStr,
			UDPPort:     udpPort,
			RunningPort: s.startupPort,
			ErrorMsg:    msg,
		})
	}

	port, err := strconv.Atoi(portStr)
	if err != nil || port < 1 || port > 65535 {
		renderErr("Укажите корректный порт (1–65535).")
		return
	}
	if pin == "" {
		renderErr("PIN-код не может быть пустым.")
		return
	}
	info, err := os.Stat(musicDir)
	if err != nil || !info.IsDir() {
		renderErr("Указанная папка с музыкой не существует или недоступна.")
		return
	}

	newCfg := Config{
		MusicDir: filepath.Clean(musicDir),
		HTTPPort: port,
		PIN:      pin,
	}
	if err := saveConfig(configFileName, newCfg); err != nil {
		renderErr("Не удалось сохранить config.json: " + err.Error())
		return
	}

	s.updateConfig(newCfg)
	log.Printf("Конфигурация обновлена: папка=%s, порт=%d", newCfg.MusicDir, newCfg.HTTPPort)
	http.Redirect(w, r, "/ui?saved=1", http.StatusSeeOther)
}

func writeJSON(w http.ResponseWriter, status int, payload any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(payload)
}

func writeJSONError(w http.ResponseWriter, status int, msg string) {
	writeJSON(w, status, map[string]string{"error": msg})
}

func openBrowser(url string) {
	if runtime.GOOS == "windows" {
		_ = exec.Command("rundll32", "url.dll,FileProtocolHandler", url).Start()
	}
}