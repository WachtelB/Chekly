package main

import (
	"io"
	"net/http"
	"strings"
	"sync"
	"time"
)

type demoResponses struct {
	mu   sync.Mutex
	next string
}

func receiptDemoRoutes(api http.Handler, token string) http.Handler {
	responses := &demoResponses{}
	mux := http.NewServeMux()
	mux.HandleFunc("POST /demo/next-response/{scenario}", requireToken(token, responses.arm))
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Authorization") == "Bearer "+token {
			scenario := responses.take(r)
			if scenario != "" {
				writeDemoResponse(w, r, api, scenario)
				return
			}
		}
		api.ServeHTTP(w, r)
	})
	return mux
}

func (d *demoResponses) arm(w http.ResponseWriter, r *http.Request) {
	scenario := r.PathValue("scenario")
	switch scenario {
	case "200", "401", "404", "409", "429", "500", "timeout", "bad-json":
	default:
		writeJSON(w, http.StatusBadRequest, errorResponse{Code: "UNKNOWN_DEMO_SCENARIO"})
		return
	}

	d.mu.Lock()
	d.next = scenario
	d.mu.Unlock()
	writeJSON(w, http.StatusOK, map[string]string{"next_response": scenario})
}

func (d *demoResponses) take(r *http.Request) string {
	d.mu.Lock()
	defer d.mu.Unlock()
	if d.next == "" {
		return ""
	}

	path := r.URL.EscapedPath()
	id, hasReceiptPrefix := strings.CutPrefix(path, "/api/receipts/")
	isDetail := hasReceiptPrefix && id != "" && !strings.Contains(id, "/")
	matches := r.Method == http.MethodGet && path == "/api/receipts"
	switch d.next {
	case "404":
		matches = r.Method == http.MethodGet && isDetail
	case "409":
		matches = r.Method == http.MethodPut && isDetail
	}
	if !matches {
		return ""
	}
	scenario := d.next
	d.next = ""
	return scenario
}

func writeDemoResponse(w http.ResponseWriter, r *http.Request, api http.Handler, scenario string) {
	switch scenario {
	case "200":
		api.ServeHTTP(w, r)
	case "401":
		w.Header().Set("WWW-Authenticate", "Bearer")
		writeJSON(w, http.StatusUnauthorized, errorResponse{Code: "UNAUTHORIZED"})
	case "404":
		writeJSON(w, http.StatusNotFound, errorResponse{Code: "NOT_FOUND"})
	case "409":
		writeJSON(w, http.StatusConflict, errorResponse{Code: "VERSION_CONFLICT"})
	case "429":
		w.Header().Set("Retry-After", "8")
		writeJSON(w, http.StatusTooManyRequests, errorResponse{Code: "TOO_MANY_REQUESTS"})
	case "500":
		writeJSON(w, http.StatusInternalServerError, errorResponse{Code: "DEMO_SERVER_ERROR"})
	case "timeout":
		timer := time.NewTimer(12 * time.Second)
		defer timer.Stop()
		select {
		case <-r.Context().Done():
		case <-timer.C:
			api.ServeHTTP(w, r)
		}
	case "bad-json":
		w.Header().Set("Content-Type", "application/json")
		w.WriteHeader(http.StatusOK)
		_, _ = io.WriteString(w, "{")
	}
}
