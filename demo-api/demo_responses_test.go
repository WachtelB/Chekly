package main

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"testing"
	"time"
)

const demoTestList = "/api/receipts?month=10&year=2026"
const demoTestDetail = "/api/receipts/1"

func TestDemoResponses(t *testing.T) {
	handler := demoTestRoutes(t)
	tests := []struct {
		scenario string
		status   int
	}{
		{"200", http.StatusOK},
		{"401", http.StatusUnauthorized},
		{"429", http.StatusTooManyRequests},
		{"500", http.StatusInternalServerError},
		{"bad-json", http.StatusOK},
	}
	for _, test := range tests {
		t.Run(test.scenario, func(t *testing.T) {
			armDemoTest(t, handler, test.scenario)
			sendReceiptRequest(t, handler, http.MethodGet, demoTestDetail, nil, http.StatusOK)
			response := sendReceiptRequest(t, handler, http.MethodGet, demoTestList, nil, test.status)
			if test.scenario == "429" && response.Header().Get("Retry-After") != "8" {
				t.Fatal("rate limit should include Retry-After")
			}
			if test.scenario == "bad-json" && response.Body.String() != "{" {
				t.Fatal("expected deliberately invalid JSON")
			}
			sendReceiptRequest(t, handler, http.MethodGet, demoTestList, nil, http.StatusOK)
		})
	}

	armDemoTest(t, handler, "404")
	sendReceiptRequest(t, handler, http.MethodGet, demoTestList, nil, http.StatusOK)
	sendReceiptRequest(t, handler, http.MethodGet, demoTestDetail, nil, http.StatusNotFound)
	before := sendReceiptRequest(t, handler, http.MethodGet, demoTestDetail, nil, http.StatusOK)

	armDemoTest(t, handler, "409")
	sendReceiptRequest(t, handler, http.MethodGet, demoTestDetail, nil, http.StatusOK)
	sendReceiptRequest(t, handler, http.MethodPut, demoTestDetail, nil, http.StatusConflict)
	sendReceiptRequest(t, handler, http.MethodPut, demoTestDetail, nil, http.StatusBadRequest)
	after := sendReceiptRequest(t, handler, http.MethodGet, demoTestDetail, nil, http.StatusOK)
	if before.Body.String() != after.Body.String() {
		t.Fatal("the simulated conflict changed the receipt")
	}
}

func TestDemoTimeoutIsOneShot(t *testing.T) {
	handler := demoTestRoutes(t)
	armDemoTest(t, handler, "timeout")
	server := httptest.NewServer(handler)
	defer server.Close()

	ctx, cancel := context.WithTimeout(context.Background(), 250*time.Millisecond)
	defer cancel()
	request, err := http.NewRequestWithContext(ctx, http.MethodGet, server.URL+demoTestList, nil)
	if err != nil {
		t.Fatal(err)
	}
	request.Header.Set("Authorization", "Bearer test-token")
	response, err := server.Client().Do(request)
	if err == nil {
		response.Body.Close()
	}
	if !errors.Is(err, context.DeadlineExceeded) {
		t.Fatalf("expected timeout, got %v", err)
	}
	sendReceiptRequest(t, handler, http.MethodGet, demoTestList, nil, http.StatusOK)
}

func demoTestRoutes(t *testing.T) http.Handler {
	t.Helper()
	store, err := openReceiptStore("receipts.json", filepath.Join(t.TempDir(), "receipts.local.json"))
	if err != nil {
		t.Fatal(err)
	}
	return receiptDemoRoutes(receiptRoutes(store, "test-token"), "test-token")
}

func armDemoTest(t *testing.T, handler http.Handler, scenario string) {
	t.Helper()
	sendReceiptRequest(t, handler, http.MethodPost, "/demo/next-response/"+scenario, nil, http.StatusOK)
}
