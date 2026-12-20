package main

import (
	"cmp"
	"net/url"
	"slices"
	"strconv"
	"strings"
)

type receipt struct {
	ID          string        `json:"id"`
	ShopName    string        `json:"shop_name"`
	ShopAddress string        `json:"shop_address"`
	Category    string        `json:"category"`
	DateText    string        `json:"date_text"`
	PurchasedAt string        `json:"purchased_at"`
	MonthIndex  int           `json:"month_index"`
	Year        int           `json:"year"`
	Items       []receiptItem `json:"items"`
	Version     int64         `json:"version"`
}

type receiptItem struct {
	ID       string `json:"id"`
	Name     string `json:"name"`
	Quantity int64  `json:"quantity"`
	PriceRub int64  `json:"price_rub"`
}

type receiptsPage struct {
	Items          []receipt `json:"items"`
	NextCursor     *string   `json:"next_cursor"`
	HasAnyInPeriod bool      `json:"has_any_in_period"`
	TotalSpentRub  int64     `json:"total_spent_rub"`
}

type receiptSearch struct {
	month    int
	year     int
	cursor   int
	limit    int
	query    string
	category string
	sort     string
}

func parseSearch(params url.Values) (receiptSearch, bool) {
	month, monthErr := strconv.Atoi(params.Get("month"))
	year, yearErr := strconv.Atoi(params.Get("year"))
	if monthErr != nil || yearErr != nil || month < 1 || month > 12 || year < 1 || year > 9999 {
		return receiptSearch{}, false
	}

	cursor, cursorErr := intParam(params, "cursor", 0)
	limit, limitErr := intParam(params, "limit", 2)
	if cursorErr != nil || limitErr != nil || cursor < 0 || limit < 1 || limit > 100 {
		return receiptSearch{}, false
	}

	sort := params.Get("sort")
	switch sort {
	case "":
		sort = "date_desc"
	case "date_desc", "amount_asc", "amount_desc":
	default:
		return receiptSearch{}, false
	}

	return receiptSearch{
		month:    month,
		year:     year,
		cursor:   cursor,
		limit:    limit,
		query:    normalize(params.Get("q")),
		category: params.Get("category"),
		sort:     sort,
	}, true
}

func intParam(params url.Values, name string, fallback int) (int, error) {
	value := params.Get(name)
	if value == "" {
		return fallback, nil
	}
	return strconv.Atoi(value)
}

func searchReceipts(receipts []receipt, search receiptSearch) receiptsPage {
	page := receiptsPage{}
	matches := make([]receipt, 0)
	for _, receipt := range receipts {
		if receipt.MonthIndex != search.month-1 || receipt.Year != search.year {
			continue
		}
		page.HasAnyInPeriod = true
		if !matchesCategory(receipt.Category, search.category) {
			continue
		}
		page.TotalSpentRub += receipt.total()
		if receipt.matches(search.query) {
			matches = append(matches, receipt)
		}
	}

	slices.SortStableFunc(matches, func(a, b receipt) int {
		switch search.sort {
		case "amount_asc":
			return cmp.Compare(a.total(), b.total())
		case "amount_desc":
			return cmp.Compare(b.total(), a.total())
		default:
			return cmp.Compare(b.PurchasedAt, a.PurchasedAt)
		}
	})

	start := min(search.cursor, len(matches))
	end := min(start+search.limit, len(matches))
	page.Items = matches[start:end]
	if end < len(matches) {
		next := strconv.Itoa(end)
		page.NextCursor = &next
	}
	return page
}

func matchesCategory(category, selected string) bool {
	if selected == "" {
		return true
	}
	name := normalize(category)
	filter := normalize(selected)
	if filter == "разное" {
		switch name {
		case "продукты", "транспорт", "кафе", "развлечения":
			return false
		default:
			return true
		}
	}
	return name == filter
}

func (r receipt) total() int64 {
	var total int64
	for _, item := range r.Items {
		total += item.Quantity * item.PriceRub
	}
	return total
}

func (r receipt) matches(query string) bool {
	for _, text := range []string{r.ShopName, r.ShopAddress, r.Category} {
		if strings.Contains(normalize(text), query) {
			return true
		}
	}
	for _, item := range r.Items {
		if strings.Contains(normalize(item.Name), query) {
			return true
		}
	}
	return false
}

func normalize(value string) string {
	return strings.ReplaceAll(strings.ToLower(strings.TrimSpace(value)), "ё", "е")
}
