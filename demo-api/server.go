package main

import (
	"encoding/json"
	"errors"
	"io"
	"log"
	"net/http"
	"os"
	"time"
)

type errorResponse struct {
	Code string `json:"code"`
}

const maxReceiptBodyBytes = 1 << 20

func main() {
	store, err := openReceiptStore("receipts.json", "receipts.local.json")
	if err != nil {
		log.Fatal(err)
	}

	token := os.Getenv("CHEKLY_DEMO_TOKEN")
	if token == "" {
		token = "chekly-demo"
	}

	handler := receiptRoutes(store, token)
	if os.Getenv("CHEKLY_DEMO_ERRORS") == "1" {
		handler = receiptDemoRoutes(handler, token)
		log.Print("One-shot response demonstration enabled")
	}

	server := &http.Server{
		Addr:              "127.0.0.1:8080",
		Handler:           handler,
		ReadHeaderTimeout: 5 * time.Second,
	}
	log.Printf("Chekly demo API: http://%s/api/receipts", server.Addr)
	log.Fatal(server.ListenAndServe())
}

func receiptRoutes(store *receiptStore, token string) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /api/receipts", requireToken(token, func(w http.ResponseWriter, r *http.Request) {
		search, valid := parseSearch(r.URL.Query())
		if !valid {
			writeJSON(w, http.StatusBadRequest, errorResponse{Code: "INVALID_SEARCH_PARAMS"})
			return
		}

		writeJSON(w, http.StatusOK, store.search(search))
	}))
	mux.HandleFunc("GET /api/receipts/{id}", requireToken(token, func(w http.ResponseWriter, r *http.Request) {
		found, err := store.find(r.PathValue("id"))
		writeReceipt(w, found, err)
	}))
	mux.HandleFunc("POST /api/receipts", requireToken(token, func(w http.ResponseWriter, r *http.Request) {
		var purchase receipt
		if !decodeReceiptBody(w, r, &purchase) {
			writeReceipt(w, receipt{}, errInvalidReceipt)
			return
		}
		saved, err := store.create(purchase)
		if err != nil {
			writeReceipt(w, receipt{}, err)
			return
		}
		writeJSON(w, http.StatusCreated, saved)
	}))
	mux.HandleFunc("PUT /api/receipts/{id}", requireToken(token, func(w http.ResponseWriter, r *http.Request) {
		var changes receiptUpdate
		if !decodeReceiptBody(w, r, &changes) {
			writeReceipt(w, receipt{}, errInvalidReceipt)
			return
		}
		saved, err := store.update(r.PathValue("id"), changes)
		writeReceipt(w, saved, err)
	}))
	mux.HandleFunc("DELETE /api/receipts/{id}", requireToken(token, func(w http.ResponseWriter, r *http.Request) {
		if err := store.delete(r.PathValue("id")); err != nil {
			writeReceipt(w, receipt{}, err)
			return
		}
		w.WriteHeader(http.StatusNoContent)
	}))
	mux.HandleFunc("/api/receipts", methodNotAllowed("GET, POST"))
	mux.HandleFunc("/api/receipts/{id}", methodNotAllowed("GET, PUT, DELETE"))
	mux.HandleFunc("/", func(w http.ResponseWriter, _ *http.Request) {
		writeJSON(w, http.StatusNotFound, errorResponse{Code: "NOT_FOUND"})
	})
	return mux
}

func decodeReceiptBody(w http.ResponseWriter, r *http.Request, target any) bool {
	decoder := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxReceiptBodyBytes))
	return decoder.Decode(target) == nil && decoder.Decode(new(json.RawMessage)) == io.EOF
}

func methodNotAllowed(allow string) http.HandlerFunc {
	return func(w http.ResponseWriter, _ *http.Request) {
		w.Header().Set("Allow", allow)
		writeJSON(w, http.StatusMethodNotAllowed, errorResponse{Code: "METHOD_NOT_ALLOWED"})
	}
}

func requireToken(token string, next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Authorization") != "Bearer "+token {
			w.Header().Set("WWW-Authenticate", "Bearer")
			writeJSON(w, http.StatusUnauthorized, errorResponse{Code: "UNAUTHORIZED"})
			return
		}
		next(w, r)
	}
}

func writeReceipt(w http.ResponseWriter, value receipt, err error) {
	switch {
	case err == nil:
		writeJSON(w, http.StatusOK, value)
	case errors.Is(err, errReceiptMissing):
		writeJSON(w, http.StatusNotFound, errorResponse{Code: "NOT_FOUND"})
	case errors.Is(err, errReceiptConflict):
		writeJSON(w, http.StatusConflict, errorResponse{Code: "VERSION_CONFLICT"})
	case errors.Is(err, errInvalidReceipt):
		writeJSON(w, http.StatusBadRequest, errorResponse{Code: "INVALID_RECEIPT"})
	default:
		log.Print("Could not save receipt")
		writeJSON(w, http.StatusInternalServerError, errorResponse{Code: "SAVE_FAILED"})
	}
}

func writeJSON(w http.ResponseWriter, status int, value any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	if err := json.NewEncoder(w).Encode(value); err != nil {
		log.Print("Could not write JSON response")
	}
}
