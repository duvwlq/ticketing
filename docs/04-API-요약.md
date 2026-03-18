# API ?붿빟

??臾몄꽌???꾩옱 肄붾뱶 湲곗??쇰줈 ?ㅼ젣 援ы쁽??API留??뺣━?⑸땲??

## ?대깽??
### `GET /events`

?대깽??紐⑸줉??議고쉶?⑸땲??

?묐떟 ?덉떆:

```json
[
  {
    "eventId": 1,
    "title": "StageFlow Spring Concert",
    "venue": "Blue Square Hall",
    "description": "A sample concert event for ticket reservation practice.",
    "schedules": [
      {
        "scheduleId": 1,
        "showTime": "2026-04-10T19:00:00"
      }
    ]
  }
]
```

### `GET /events/{eventId}`

?대깽???곸꽭? ?곌껐???ㅼ?以꾩쓣 議고쉶?⑸땲??

### `GET /events/{eventId}/schedules`

?대깽?몃퀎 ?ㅼ?以?紐⑸줉留??곕줈 議고쉶?⑸땲??

## ??
### `POST /events/{eventId}/queue?userId={userId}`

?湲곗뿴??吏꾩엯?⑸땲??

?묐떟 ?덉떆:

```json
{
  "queueToken": "8af8...",
  "userId": 1,
  "eventId": 1,
  "position": 3
}
```

### `GET /events/{eventId}/queue/position?queueToken={token}`

?꾩옱 ?湲??쒕쾲怨??덉긽 ?湲??쒓컙??議고쉶?⑸땲??

### `POST /events/{eventId}/queue/allow?count=1`

?湲곗뿴 ???ъ슜?먯뿉寃??낆옣 ?좏겙??諛쒓툒?⑸땲??

?ы듃?대━???쒖뿰?먯꽌???댁쁺???쒖뼱 API泥섎읆 ?ъ슜?⑸땲??

### `GET /events/{eventId}/queue/enter?queueToken={token}`

?대떦 ?좏겙???꾩옱 ?낆옣 媛?ν븳 ?곹깭?몄? 議고쉶?⑸땲??

## 醫뚯꽍

### `GET /schedules/{scheduleId}/seats`

?ㅼ?以꾨퀎 醫뚯꽍 紐⑸줉??議고쉶?⑸땲??

?묐떟 ?덉떆:

```json
[
  {
    "id": 1,
    "scheduleId": 1,
    "seatNumber": "A-01",
    "price": 120000,
    "status": "AVAILABLE"
  }
]
```

醫뚯꽍 ?곹깭???꾨옒 3媛쒖엯?덈떎.

- `AVAILABLE`
- `RESERVED`
- `SOLD`

## ?덉빟

### `POST /reservations`

?덉빟???앹꽦?⑸땲??

?붿껌 body:

```json
{
  "seatId": 30,
  "userId": 1
}
```

?꾩닔 ?ㅻ뜑:

```http
X-Queue-Token: <queue-token>
```

?섎?:

- `seatId`: ?덉빟??醫뚯꽍 ID
- `userId`: ?덉빟 ?붿껌 ?ъ슜??ID
- `X-Queue-Token`: ?湲곗뿴 ?듦낵 ?щ?瑜?寃利앺븯???좏겙

?묐떟 ?덉떆:

```json
{
  "reservationId": 100,
  "userId": 1,
  "seatId": 30,
  "reservationStatus": "PENDING",
  "reservedAt": "2026-03-18T21:00:00"
}
```

### `GET /reservations/{reservationId}`

?덉빟 ?곸꽭瑜?議고쉶?⑸땲??

### `GET /users/{userId}/reservations`

?ъ슜?먮퀎 ?덉빟 紐⑸줉??議고쉶?⑸땲??

### `POST /reservations/{reservationId}/payment-success`

寃곗젣 ?깃났???쒕??덉씠?섑빀?덈떎.

- ?덉빟 ?곹깭: `PENDING -> CONFIRMED`
- 醫뚯꽍 ?곹깭: `RESERVED -> SOLD`

### `POST /reservations/{reservationId}/payment-failure`

寃곗젣 ?ㅽ뙣瑜??쒕??덉씠?섑빀?덈떎.

- ?덉빟 ?곹깭: `PENDING -> CANCELLED`
- 醫뚯꽍 ?곹깭: `RESERVED -> AVAILABLE`

## ?덉쇅 肄붾뱶

二쇱슂 ?덉쇅 肄붾뱶???꾨옒? 媛숈뒿?덈떎.

- `EVENT_NOT_FOUND`
- `SCHEDULE_NOT_FOUND`
- `SEAT_NOT_FOUND`
- `USER_NOT_FOUND`
- `RESERVATION_NOT_FOUND`
- `INVALID_QUEUE_TOKEN`
- `SEAT_ALREADY_RESERVED`
- `SEAT_LOCKED`
- `PAYMENT_ALREADY_PROCESSED`
- `INVALID_REQUEST`

## 以묒슂???ㅺ퀎 ?ъ씤??
- ??議고쉶 API???쒖닔 議고쉶?ъ빞 ?⑸땲??
- ?덉빟 API??臾몄꽌? 媛숈? 怨꾩빟???ъ슜?댁빞 ?⑸땲??
- ?덉빟 ?앹꽦? Queue ?좏겙 寃利앹쓣 ?듦낵???ъ슜?먮쭔 媛?ν빀?덈떎.
- 醫뚯꽍 蹂댄샇??Redis Lock?쇰줈 泥섎━?⑸땲??


