import { expect, test, type Page } from "@playwright/test";

const userPassword = requireCredential("TICKETING_USER_PASSWORD");
const operatorPassword = requireCredential("TICKETING_OPERATOR_PASSWORD");

test.beforeEach(async ({ page }) => {
  page.on("response", (response) => {
    if (response.status() >= 400) {
      console.log(`HTTP ${response.status()} ${new URL(response.url()).pathname}`);
    }
  });
  page.on("pageerror", (error) => console.log(`Browser error: ${error.message}`));
  page.on("requestfailed", (request) => {
    console.log(`Request failed: ${new URL(request.url()).pathname} ${request.failure()?.errorText}`);
  });
});

test("queue, payment settlement, expiration, and conflict feedback", async ({ page }) => {
  const publicRequestsWithAuthorization: string[] = [];
  page.on("request", (request) => {
    const pathname = new URL(request.url()).pathname;
    if (isPublicBackendPath(pathname) && request.headers().authorization) {
      publicRequestsWithAuthorization.push(pathname);
    }
  });
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "백엔드에서 도착한 이벤트" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "StageFlow Live" })).toBeVisible();
  await page.getByRole("link", { name: /상세 보기/ }).click();
  await expect(page).toHaveURL(/\/events\/1$/);

  await joinQueueAndOpenSeats(page, 11);
  await reserveSeat(page, "A-01");

  await expect(page.getByRole("heading", { name: "좌석을 확보했습니다" })).toBeVisible();
  await expect(page.getByText("PENDING", { exact: true }).first()).toBeVisible();
  await expect(page.getByText("HELD", { exact: true })).toBeVisible();
  await expect(page.getByText("CONSUMED", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "결제 및 예약 확정" }).click();
  await expect(page.getByRole("heading", { name: "예약 확정 완료" })).toBeVisible();
  await expect(page.getByText("PAID", { exact: true }).first()).toBeVisible();
  await expect(page.getByText("CAPTURED", { exact: true })).toBeVisible();
  await expect(page.getByText("SEAT 301 · SOLD")).toBeVisible();
  await page.getByRole("button", { name: "결제 취소 및 전액 환불" }).click();
  await expect(page.getByRole("heading", { name: "예약 취소 완료" })).toBeVisible();
  await expect(page.getByText("REFUNDED", { exact: true }).last()).toBeVisible();
  await expect(page.getByText("SEAT 301 · AVAILABLE")).toBeVisible();

  await resetSession(page);
  await page.setViewportSize({ width: 390, height: 844 });
  await joinQueueAndOpenSeats(page, 12);
  await expect(page.getByRole("button", { name: "A-01 VIP AVAILABLE" })).toBeEnabled();
  await reserveSeat(page, "A-02");
  const declineScript = await page.request.post("/backend/demo/payments/faults/charge", {
    headers: basicAuthHeaders("operator", operatorPassword),
    data: { scenario: "DECLINE" },
  });
  expect(declineScript.status()).toBe(202);
  await page.getByRole("button", { name: "결제 및 예약 확정" }).click();
  await expect(page.getByText("PAYMENT_FAILED", { exact: true }).first()).toBeVisible();
  await page.getByRole("button", { name: "결제 재시도" }).click();
  await expect(page.getByRole("heading", { name: "예약 확정 완료" })).toBeVisible();
  await expect(page.getByText("PAID", { exact: true }).first()).toBeVisible();
  await expect(page.getByText("SEAT 302 · SOLD")).toBeVisible();
  expect(await hasNoHorizontalOverflow(page)).toBe(true);

  await resetSession(page);
  await page.setViewportSize({ width: 1440, height: 900 });
  await joinQueueAndOpenSeats(page, 13);
  await reserveSeat(page, "A-03");
  await expect(page.getByText("00:00", { exact: true })).toBeVisible({ timeout: 15_000 });
  await page.getByRole("link", { name: "만료 작업 제어" }).click();
  await page.getByRole("button", { name: "EXPIRATION 실행" }).click();
  await expect(page.getByText("예약 ID 903")).toBeVisible();
  await page.getByRole("link", { name: "예약 상태 확인" }).click();
  await expect(page.getByRole("heading", { name: "예약 보류 만료" })).toBeVisible();
  await expect(page.getByText("SEAT 303 · AVAILABLE")).toBeVisible();

  await resetSession(page);
  await joinQueueAndOpenSeats(page, 11);
  await page.getByRole("button", { name: "A-04 VIP AVAILABLE" }).click();

  const competingQueueResponse = await page.request.post("/backend/queue/entries", {
    headers: basicAuthHeaders("user12", userPassword),
    data: { eventId: 1 },
  });
  expect(competingQueueResponse.status()).toBe(201);
  const competingQueue = await competingQueueResponse.json() as { token: string };
  const admissionResponse = await page.request.post("/backend/demo/events/1/admit?limit=1", {
    headers: basicAuthHeaders("operator", operatorPassword),
  });
  expect(admissionResponse.ok()).toBe(true);
  const competingReservation = await page.request.post("/backend/reservations", {
    headers: {
      ...basicAuthHeaders("user12", userPassword),
      "X-Queue-Token": competingQueue.token,
    },
    data: { seatId: 304 },
  });
  expect(competingReservation.status()).toBe(201);

  await page.getByRole("button", { name: "이 좌석 예약" }).click();
  await expect(page.getByText("SEAT_NOT_RESERVABLE", { exact: true })).toBeVisible();
  await expect(page.getByRole("button", { name: "A-04 VIP HELD" })).toBeDisabled();
  expect(publicRequestsWithAuthorization).toEqual([]);
});

test("shows auth errors and preserves owner state after wrong-owner requests", async ({ page }) => {
  await page.goto("/events/1");
  await selectUserCredential(page, 13, "invalid-password");
  await page.getByRole("button", { name: "대기열 진입" }).click();
  await expect(page.getByText("UNAUTHENTICATED", { exact: true })).toBeVisible();

  await page.goto("/demo/control");
  await setOperatorCredential(page, "user12", userPassword);
  await page.getByRole("button", { name: "ADMISSION 실행" }).click();
  await expect(page.getByText("ACCESS_DENIED", { exact: true })).toBeVisible();

  const ownerHeaders = basicAuthHeaders("user13", userPassword);
  const wrongOwnerHeaders = basicAuthHeaders("user11", userPassword);
  const queueResponse = await page.request.post("/backend/queue/entries", {
    headers: ownerHeaders,
    data: { eventId: 1 },
  });
  expect(queueResponse.status()).toBe(201);
  const queue = await queueResponse.json() as { token: string };
  const admissionResponse = await page.request.post("/backend/demo/events/1/admit?limit=1", {
    headers: basicAuthHeaders("operator", operatorPassword),
  });
  expect(admissionResponse.ok()).toBe(true);
  const reservationResponse = await page.request.post("/backend/reservations", {
    headers: { ...ownerHeaders, "X-Queue-Token": queue.token },
    data: { seatId: 305 },
  });
  expect(reservationResponse.status()).toBe(201);
  const reservation = await reservationResponse.json() as { reservationId: number };

  const wrongOwnerResponses = await Promise.all([
    page.request.get(`/backend/queue/entries/${queue.token}`, { headers: wrongOwnerHeaders }),
    page.request.get(`/backend/reservations/${reservation.reservationId}`, { headers: wrongOwnerHeaders }),
    page.request.post(`/backend/reservations/${reservation.reservationId}/cancel`, { headers: wrongOwnerHeaders }),
  ]);
  expect(wrongOwnerResponses.map((response) => response.status())).toEqual([404, 404, 404]);

  await page.evaluate(({ reservationId, password }) => {
    window.sessionStorage.setItem("stageflow.demo-session.v2", JSON.stringify({
      session: { userId: 11, reservationId },
      credentials: { user: { username: "user11", password } },
    }));
  }, { reservationId: reservation.reservationId, password: userPassword });
  await page.goto(`/reservations/${reservation.reservationId}`);
  await expect(page.getByText("RESERVATION_NOT_FOUND", { exact: true })).toBeVisible();

  const ownerQueue = await page.request.get(`/backend/queue/entries/${queue.token}`, {
    headers: ownerHeaders,
  });
  const ownerReservation = await page.request.get(`/backend/reservations/${reservation.reservationId}`, {
    headers: ownerHeaders,
  });
  expect(await ownerQueue.json()).toMatchObject({ status: "CONSUMED", userId: 13 });
  expect(await ownerReservation.json()).toMatchObject({
    status: "PENDING",
    seatStatus: "HELD",
    userId: 13,
    seatId: 305,
  });
});

test("shows rate-limit cooldown and blocks early retry", async ({ page }) => {
  await page.route("**/backend/events", async (route) => {
    await route.fulfill({
      status: 429,
      headers: {
        "Content-Type": "application/json",
        "Retry-After": "3",
      },
      body: JSON.stringify({
        code: "RATE_LIMITED",
        message: "Request quota exceeded",
        timestamp: "2026-07-24T00:00:00Z",
      }),
    });
  });

  await page.goto("/");

  await expect(page.getByRole("heading", { name: "요청이 잠시 제한되었습니다" }))
    .toBeVisible();
  await expect(page.getByText("RATE_LIMITED", { exact: true })).toBeVisible();
  await expect(page.getByRole("button", { name: /초 후 다시 시도/ })).toBeDisabled();
  await expect(page.getByRole("button", { name: "다시 시도" }))
    .toBeEnabled({ timeout: 5_000 });
});

async function joinQueueAndOpenSeats(page: Page, userId: number) {
  await page.goto("/events/1");
  const principal = page.getByRole("combobox", { name: "USER PRINCIPAL" });
  for (let attempt = 0; attempt < 2 && !(await principal.isVisible()); attempt += 1) {
    const retry = page.getByRole("button", { name: "다시 시도" });
    if (await retry.isVisible()) await retry.click();
    await expect(principal.or(retry).first()).toBeVisible();
  }
  await expect(principal).toBeVisible();
  await selectUserCredential(page, userId, userPassword);
  await page.getByRole("button", { name: "대기열 진입" }).click();
  await expect(page).toHaveURL(/\/queue$/);
  await expect(page.getByText("WAITING", { exact: true })).toBeVisible();

  await page.goto("/demo/control");
  await setOperatorCredential(page, "operator", operatorPassword);
  await page.getByRole("button", { name: "ADMISSION 실행" }).click();
  await expect(page.getByText("ALLOWED", { exact: true })).toBeVisible();
  await page.goto("/queue");
  await expect(page.getByText("ALLOWED", { exact: true })).toBeVisible();
  await page.getByRole("link", { name: "좌석 선택" }).click();
  await expect(page.getByRole("heading", { name: "좌석 재고 선택" })).toBeVisible();
}

async function reserveSeat(page: Page, seatNumber: string) {
  await page.getByRole("button", { name: `${seatNumber} VIP AVAILABLE` }).click();
  await page.getByRole("button", { name: "이 좌석 예약" }).click();
  await expect(page).toHaveURL(/\/reservations\/\d+$/);
}

async function resetSession(page: Page) {
  await page.goto("/demo/control");
  await page.getByRole("button", { name: "세션 초기화" }).click();
}

async function hasNoHorizontalOverflow(page: Page) {
  return page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth);
}

async function selectUserCredential(page: Page, userId: number, password: string) {
  await page.getByRole("combobox", { name: "USER PRINCIPAL" }).selectOption(`user${userId}`);
  await page.getByLabel("USER PASSWORD").fill(password);
}

async function setOperatorCredential(page: Page, username: string, password: string) {
  await page.getByLabel("OPERATOR USERNAME").fill(username);
  await page.getByLabel("OPERATOR PASSWORD").fill(password);
}

function isPublicBackendPath(pathname: string) {
  return pathname.startsWith("/backend/events") || pathname.startsWith("/backend/schedules");
}

function basicAuthHeaders(username: string, password: string) {
  return { Authorization: `Basic ${Buffer.from(`${username}:${password}`).toString("base64")}` };
}

function requireCredential(name: "TICKETING_USER_PASSWORD" | "TICKETING_OPERATOR_PASSWORD") {
  const value = process.env[name];
  if (!value) {
    throw new Error(`${name} must be supplied by the E2E runner.`);
  }
  return value;
}
