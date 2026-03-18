import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 20,
  duration: '30s',
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const SCHEDULE_ID = __ENV.SCHEDULE_ID || '1';

export default function () {
  const response = http.get(`${BASE_URL}/schedules/${SCHEDULE_ID}/seats`);

  check(response, {
    'seat query status is 200': (res) => res.status === 200,
    'seat query returns array': (res) => Array.isArray(res.json()),
  });

  sleep(1);
}
