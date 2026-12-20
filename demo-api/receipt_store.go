package main

import (
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"slices"
	"strings"
	"sync"
	"time"
)

var (
	errReceiptMissing  = errors.New("receipt not found")
	errReceiptConflict = errors.New("receipt version conflict")
	errInvalidReceipt  = errors.New("invalid receipt update")
)

type receiptUpdate struct {
	ShopName    string        `json:"shop_name"`
	ShopAddress string        `json:"shop_address"`
	Category    string        `json:"category"`
	Items       []receiptItem `json:"items"`
	Version     int64         `json:"version"`
}

type receiptStore struct {
	mu       sync.RWMutex
	receipts []receipt
	path     string
}

func openReceiptStore(seedPath, savedPath string) (*receiptStore, error) {
	data, err := os.ReadFile(savedPath)
	if errors.Is(err, os.ErrNotExist) {
		data, err = os.ReadFile(seedPath)
	}
	if err != nil {
		return nil, err
	}

	var receipts []receipt
	if err := json.Unmarshal(data, &receipts); err != nil {
		return nil, err
	}
	for i := range receipts {
		if receipts[i].Version == 0 {
			receipts[i].Version = 1
		}
	}
	return &receiptStore{receipts: receipts, path: savedPath}, nil
}

func (s *receiptStore) search(search receiptSearch) receiptsPage {
	s.mu.RLock()
	defer s.mu.RUnlock()
	return searchReceipts(s.receipts, search)
}

func (s *receiptStore) find(id string) (receipt, error) {
	s.mu.RLock()
	defer s.mu.RUnlock()
	for _, current := range s.receipts {
		if current.ID == id {
			return current, nil
		}
	}
	return receipt{}, errReceiptMissing
}

func (s *receiptStore) create(purchase receipt) (receipt, error) {
	purchase.ShopName = strings.TrimSpace(purchase.ShopName)
	purchase.ShopAddress = strings.TrimSpace(purchase.ShopAddress)
	purchase.Category = strings.TrimSpace(purchase.Category)
	purchase.Version = 1
	date, err := time.Parse("2006-01-02T15:04:05", purchase.PurchasedAt)
	fields := receiptUpdate{ShopName: purchase.ShopName, Items: purchase.Items, Version: purchase.Version}
	if err != nil || date.Year() != purchase.Year || int(date.Month())-1 != purchase.MonthIndex ||
		strings.TrimSpace(purchase.ID) == "" || purchase.Category == "" || strings.TrimSpace(purchase.DateText) == "" || !fields.valid() {
		return receipt{}, errInvalidReceipt
	}

	s.mu.Lock()
	defer s.mu.Unlock()
	for _, current := range s.receipts {
		if current.ID != purchase.ID {
			continue
		}
		if current.ShopName == purchase.ShopName && current.ShopAddress == purchase.ShopAddress &&
			current.Category == purchase.Category && current.PurchasedAt == purchase.PurchasedAt &&
			current.DateText == purchase.DateText && slices.Equal(current.Items, purchase.Items) {
			return current, nil
		}
		return receipt{}, errReceiptConflict
	}

	updated := append(append([]receipt(nil), s.receipts...), purchase)
	if err := saveReceipts(s.path, updated); err != nil {
		return receipt{}, err
	}
	s.receipts = updated
	return purchase, nil
}

func (s *receiptStore) update(id string, changes receiptUpdate) (receipt, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for index, current := range s.receipts {
		if current.ID != id {
			continue
		}
		if !changes.valid() {
			return receipt{}, errInvalidReceipt
		}
		if current.Version != changes.Version {
			return receipt{}, errReceiptConflict
		}

		current.ShopName = strings.TrimSpace(changes.ShopName)
		current.ShopAddress = strings.TrimSpace(changes.ShopAddress)
		current.Category = strings.TrimSpace(changes.Category)
		current.Items = changes.Items
		current.Version++
		updated := append([]receipt(nil), s.receipts...)
		updated[index] = current
		if err := saveReceipts(s.path, updated); err != nil {
			return receipt{}, err
		}
		s.receipts = updated
		return current, nil
	}
	return receipt{}, errReceiptMissing
}

func (s *receiptStore) delete(id string) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	for index, current := range s.receipts {
		if current.ID != id {
			continue
		}
		updated := slices.Delete(slices.Clone(s.receipts), index, index+1)
		if err := saveReceipts(s.path, updated); err != nil {
			return err
		}
		s.receipts = updated
		return nil
	}
	return nil
}

func (changes receiptUpdate) valid() bool {
	if strings.TrimSpace(changes.ShopName) == "" || len(changes.Items) == 0 || changes.Version < 1 {
		return false
	}
	ids := make(map[string]bool, len(changes.Items))
	for _, item := range changes.Items {
		if ids[item.ID] || strings.TrimSpace(item.ID) == "" || strings.TrimSpace(item.Name) == "" ||
			item.Quantity < 1 || item.PriceRub < 1 {
			return false
		}
		ids[item.ID] = true
	}
	return true
}

func saveReceipts(path string, receipts []receipt) error {
	file, err := os.CreateTemp(filepath.Dir(path), ".receipts-*.tmp")
	if err != nil {
		return err
	}
	defer os.Remove(file.Name())
	defer file.Close()

	encoder := json.NewEncoder(file)
	encoder.SetIndent("", "  ")
	encoder.SetEscapeHTML(false)
	if err := encoder.Encode(receipts); err != nil {
		return err
	}
	if err := file.Sync(); err != nil {
		return err
	}
	if err := file.Close(); err != nil {
		return err
	}
	return os.Rename(file.Name(), path)
}
