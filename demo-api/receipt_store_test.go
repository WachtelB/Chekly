package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
)

func TestReceiptRoutes(t *testing.T) {
	path := filepath.Join(t.TempDir(), "receipts.local.json")
	store, err := openReceiptStore("receipts.json", path)
	if err != nil {
		t.Fatal(err)
	}
	handler := receiptRoutes(store, "test-token")
	response := sendReceiptRequest(t, handler, http.MethodGet, "/api/receipts/1", nil, http.StatusOK)
	var original receipt
	if err := json.Unmarshal(response.Body.Bytes(), &original); err != nil {
		t.Fatal(err)
	}

	sendReceiptRequest(t, handler, http.MethodGet, "/api/receipts/missing", nil, http.StatusNotFound)
	changes := receiptUpdate{ShopName: "Первое изменение", ShopAddress: original.ShopAddress, Category: original.Category,
		Items: original.Items, Version: original.Version}
	sendReceiptRequest(t, handler, http.MethodPut, "/api/receipts/1", changes, http.StatusOK)
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	if !bytes.Contains(data, []byte("\n    \"shop_name\"")) || !bytes.Contains(data, []byte("\n  },\n  {\n")) {
		t.Fatal("saved receipt fields and objects should be on separate lines")
	}
	changes.ShopName = "Устаревшее изменение"
	sendReceiptRequest(t, handler, http.MethodPut, "/api/receipts/1", changes, http.StatusConflict)

	reopened, err := openReceiptStore("receipts.json", path)
	if err != nil {
		t.Fatal(err)
	}
	saved, err := reopened.find("1")
	if err != nil || saved.ShopName != "Первое изменение" || saved.Version != original.Version+1 {
		t.Fatalf("unexpected persisted receipt: %q, version %d, error %v", saved.ShopName, saved.Version, err)
	}

	changes.Version = saved.Version
	sendReceiptRequest(t, receiptRoutes(reopened, "test-token"), http.MethodPut, "/api/receipts/1", changes, http.StatusOK)
}

func TestDeleteReceiptPersistsAndCanBeRetried(t *testing.T) {
	path := filepath.Join(t.TempDir(), "receipts.local.json")
	store, err := openReceiptStore("receipts.json", path)
	if err != nil {
		t.Fatal(err)
	}
	handler := receiptRoutes(store, "test-token")
	sendReceiptRequest(t, handler, http.MethodDelete, "/api/receipts/1", nil, http.StatusNoContent)
	sendReceiptRequest(t, handler, http.MethodDelete, "/api/receipts/1", nil, http.StatusNoContent)

	reopened, err := openReceiptStore("receipts.json", path)
	if err != nil {
		t.Fatal(err)
	}
	sendReceiptRequest(t, receiptRoutes(reopened, "test-token"), http.MethodGet, "/api/receipts/1", nil, http.StatusNotFound)
}

func TestCreateReceiptPersistsAndDoesNotDuplicateOnRetry(t *testing.T) {
	path := filepath.Join(t.TempDir(), "receipts.local.json")
	store, err := openReceiptStore("receipts.json", path)
	if err != nil {
		t.Fatal(err)
	}
	handler := receiptRoutes(store, "test-token")
	purchase := receipt{
		ID: "created", ShopName: "Новый магазин", Category: "Продукты",
		DateText: "2 дек. 2026, 12:00", PurchasedAt: "2026-12-02T12:00:00", MonthIndex: 11, Year: 2026,
		Items: []receiptItem{{ID: "item", Name: "Покупка", Quantity: 1, PriceRub: 950}},
	}
	sendReceiptRequest(t, handler, http.MethodPost, "/api/receipts", purchase, http.StatusCreated)
	sendReceiptRequest(t, handler, http.MethodPost, "/api/receipts", purchase, http.StatusCreated)
	purchase.ShopName = "Другой магазин"
	sendReceiptRequest(t, handler, http.MethodPost, "/api/receipts", purchase, http.StatusConflict)
	invalid := purchase
	invalid.MonthIndex = 0
	sendReceiptRequest(t, handler, http.MethodPost, "/api/receipts", invalid, http.StatusBadRequest)

	reopened, err := openReceiptStore("receipts.json", path)
	if err != nil {
		t.Fatal(err)
	}
	response := sendReceiptRequest(t, receiptRoutes(reopened, "test-token"), http.MethodGet,
		"/api/receipts?month=12&year=2026", nil, http.StatusOK)
	var page receiptsPage
	if err := json.Unmarshal(response.Body.Bytes(), &page); err != nil {
		t.Fatal(err)
	}
	if len(page.Items) != 1 || page.TotalSpentRub != 950 || page.Items[0].ID != purchase.ID || page.Items[0].Version != 1 {
		t.Fatalf("expected one persisted receipt, got %+v", page)
	}
}

func TestHistoryGroupsUnknownCategoriesWithOther(t *testing.T) {
	items := []receiptItem{{ID: "item", Name: "Товар", Quantity: 1, PriceRub: 100}}
	receipts := []receipt{
		{ID: "books", Category: "Книги", Year: 2026, MonthIndex: 9, Items: items},
		{ID: "other", Category: "Разное", Year: 2026, MonthIndex: 9, Items: items},
		{ID: "cafes", Category: " КАФЕ ", Year: 2026, MonthIndex: 9, Items: items},
	}
	query := receiptSearch{month: 10, year: 2026, limit: 1, category: "Разное"}
	first := searchReceipts(receipts, query)
	if len(first.Items) != 1 || first.Items[0].ID != "books" || first.TotalSpentRub != 200 || first.NextCursor == nil {
		t.Fatalf("unexpected first page: %+v", first)
	}
	query.cursor = 1
	second := searchReceipts(receipts, query)
	if len(second.Items) != 1 || second.Items[0].ID != "other" || second.TotalSpentRub != 200 || second.NextCursor != nil {
		t.Fatalf("unexpected second page: %+v", second)
	}
}

func sendReceiptRequest(t *testing.T, handler http.Handler, method, path string, value any, status int) *httptest.ResponseRecorder {
	t.Helper()
	body, err := json.Marshal(value)
	if err != nil {
		t.Fatal(err)
	}
	request := httptest.NewRequest(method, path, bytes.NewReader(body))
	request.Header.Set("Authorization", "Bearer test-token")
	response := httptest.NewRecorder()
	handler.ServeHTTP(response, request)
	if response.Code != status {
		t.Fatalf("%s %s: got HTTP %d, want %d: %s", method, path, response.Code, status, response.Body.String())
	}
	return response
}
