import { check, sleep } from 'k6';
import http from 'k6/http';

const baseUrl = __ENV.BASE_URL || 'http://127.0.0.1:8080';

export const options = {
  vus: Number(__ENV.VUS || '8'),
  duration: __ENV.DURATION || '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<300'],
    checks: ['rate>0.99'],
  },
};

export default function () {
  const itemCode = __VU % 2 === 0 ? 'DM-100' : 'DM-200';
  const response = http.get(`${baseUrl}/api/mes/production-results?itemCode=${itemCode}&limit=50`, {
    tags: { name: 'GET /api/mes/production-results' },
  });
  check(response, {
    '조회 성공': (r) => r.status === 200,
    '시드 데이터 50건과 품목 확인': (r) => {
      if (r.status !== 200) return false;
      const results = r.json();
      return (
        Array.isArray(results) &&
        results.length === 50 &&
        results.every((row) => row.itemCode === itemCode)
      );
    },
  });
  sleep(0.15);
}
