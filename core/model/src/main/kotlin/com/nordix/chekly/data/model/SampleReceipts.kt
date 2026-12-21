package com.nordix.chekly.data.model

val sampleReceipts = listOf(
    Receipt(
        id = "1",
        shopName = "Пятёрочка",
        shopAddress = "Москва, Каширское ш., 31",
        category = "Продукты",
        dateText = "25 окт. 2026, 18:40",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("1_1", "Молоко домик в деревне 3.2%", 2, 95),
            ReceiptItem("1_2", "Филе куриное охлажденное", 1, 420),
            ReceiptItem("1_3", "Сыр Российский 200г", 1, 240),
            ReceiptItem("1_4", "Кофе зерновой 1кг", 1, 1370)
        )
    ),
    Receipt(
        id = "2",
        shopName = "Яндекс Заправки",
        shopAddress = "Москва, Варшавское ш., 141",
        category = "Транспорт",
        dateText = "24 окт. 2026, 09:15",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("2_1", "АИ-95 (35 л)", 35, 60)
        )
    ),
    Receipt(
        id = "3",
        shopName = "Вкусно и точка",
        shopAddress = "Москва, м. Каширская",
        category = "Кафе",
        dateText = "24 окт. 2026, 13:20",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("3_1", "Биг Спешиал Комбо", 1, 465),
            ReceiptItem("3_2", "Наггетсы 9 шт.", 1, 165),
            ReceiptItem("3_3", "Капучино большой", 1, 170)
        )
    ),
    Receipt(
        id = "4",
        shopName = "Киномакс",
        shopAddress = "ТРЦ Москворечье",
        category = "Развлечения",
        dateText = "22 окт. 2026, 20:00",
        monthIndex = 9,
        year = 2026,
        items = listOf(
            ReceiptItem("4_1", "Билет в кино VIP", 2, 650),
            ReceiptItem("4_2", "Попкорн карамельный большой", 1, 500)
        )
    ),
    Receipt(
        id = "5",
        shopName = "Перекрёсток",
        shopAddress = "Москва, пр-т Андропова, 22",
        category = "Продукты",
        dateText = "15 нояб. 2026, 19:10",
        monthIndex = 10,
        year = 2026,
        items = listOf(
            ReceiptItem("5_1", "Форель слабосолёная 200г", 1, 590),
            ReceiptItem("5_2", "Авокадо Хасс", 2, 180)
        )
    )
)
