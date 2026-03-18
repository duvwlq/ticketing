import http from 'k6/http';
import { Counter } from 'k6/metrics';
import { check, sleep } from 'k6';

export const options = {
  vus: Number(__ENV.VUS || 50),
  duration: __ENV.DURATION || '20s',
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const USER_ID = Number(__ENV.USER_ID || 1);
const SEAT_ID = Number(__ENV.SEAT_ID || 1);
const QUEUE_TOKEN = __ENV.QUEUE_TOKEN || 'missing-queue-token';

const createdCounter = new Counter('reservation_created');
const conflictCounter = new Counter('reservation_conflict');
const forbiddenCounter = new Counter('reservation_forbidden');

export default function () {
  const payload = JSON.stringify({
    userId: USER_ID,
    seatId: SEAT_ID,
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
      'X-Queue-Token': QUEUE_TOKEN,
    },
  };

  const response = http.post(`${BASE_URL}/reservations`, payload, params);

  if (response.status === 201) {
    createdCounter.add(1);
  }

  if (response.status === 409) {
    conflictCounter.add(1);
  }

  if (response.status === 403) {
    forbiddenCounter.add(1);
  }

  check(response, {
    'handled by reservation guard': (res) => res.status === 201 || res.status === 403 || res.status === 409,
  });

  sleep(1);
}
