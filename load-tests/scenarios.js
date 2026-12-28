import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';

const MEMBER = __ENV.MEMBER_URL || 'http://127.0.0.1:18081';
const COMMERCE = __ENV.COMMERCE_URL || 'http://127.0.0.1:18082';
const PRODUCTS = 100;
const MEMBERS = 100;
const JSON_HEADERS = { 'Content-Type': 'application/json' };

const scenarios = {
  'product-detail': productDetail,
  'product-list': productList,
  'place-order': placeOrder,
  // 조회 90%, 주문 10%
  mixed: (data) => {
    const turn = exec.scenario.iterationInTest % 10;
    if (turn === 0) placeOrder(data);
    else if (turn < 7) productDetail(data);
    else productList(data);
  },
};

const scenario = __ENV.SCENARIO || 'mixed';
if (!scenarios[scenario]) throw new Error(`시나리오는 ${Object.keys(scenarios).join(', ')} 중 하나여야 합니다.`);

const duration = __ENV.DURATION || '30s';
const rate = Number(__ENV.RATE || 0);

export const options = {
  // RATE를 정하면 1초에 보내는 요청 수를 고정하고, 정하지 않으면 VUS명이 쉬지 않고 보낸다.
  scenarios: {
    load: rate
      ? { executor: 'constant-arrival-rate', rate, duration, preAllocatedVUs: 200, maxVUs: 1000 }
      : { executor: 'constant-vus', vus: Number(__ENV.VUS || 50), duration },
  },
  // 상태 코드별로 나누지 않아야 Grafana에서 API별 실패 비율과 응답 시간을 그대로 볼 수 있다.
  systemTags: ['scenario', 'method', 'name'],
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
  // 결과에서 준비 요청을 빼려고 load 시나리오의 값을 따로 모은다.
  thresholds: { 'http_req_duration{scenario:load}': ['max>=0'] },
  tags: { implementation: __ENV.IMPLEMENTATION || 'unknown' },
};

/** 다른 테스트가 남긴 데이터에 기대지 않도록 쓸 상품과 회원을 직접 만든다. */
export function setup() {
  const seed = Date.now().toString().slice(-8);
  const products = http
    .batch(Array.from({ length: PRODUCTS }, (_, i) => post(`${COMMERCE}/api/v1/admin/products`, { name: `부하 ${i}`, price: 1000, stockQuantity: 2000000000 })))
    .map((response) => created(response).id)
    .sort((a, b) => a - b);
  const members =
    scenario === 'place-order' || scenario === 'mixed'
      ? http
          .batch(Array.from({ length: MEMBERS }, (_, i) => post(`${MEMBER}/api/v1/members`, { name: `부하 ${i}`, phoneNumber: `9${seed}${String(i).padStart(3, '0')}`, gender: 'FEMALE' })))
          .map((response) => created(response).id)
      : [];

  return { products, members };
}

export default function (data) {
  // run.mjs가 준비와 마무리를 뺀 구간의 CPU를 재도록 시작한 시각을 알린다.
  if (exec.scenario.iterationInTest === 0) console.log(`LOAD_STARTED_AT=${exec.scenario.startTime}`);
  scenarios[scenario](data);
}

function productDetail({ products }) {
  expectStatus(200, http.get(`${COMMERCE}/api/v1/products/${pick(products)}`, params(200, '상품 상세 조회')));
}

function productList({ products }) {
  // 뒤에 20개가 남는 상품만 골라 항상 한 페이지를 가득 채운다.
  const lastProductId = products[Math.floor(Math.random() * (PRODUCTS - 20))];
  expectStatus(200, http.get(`${COMMERCE}/api/v1/products?size=20&lastProductId=${lastProductId}`, params(200, '상품 목록 조회')));
}

function placeOrder({ products, members }) {
  const body = JSON.stringify({ items: [{ productId: pick(products), quantity: 1 }] });
  const headers = { ...JSON_HEADERS, 'User-Id': String(pick(members)), 'Idempotency-Key': `${exec.vu.idInTest}-${exec.vu.iterationInInstance}-${Date.now()}` };
  expectStatus(201, http.post(`${COMMERCE}/api/v1/orders`, body, { ...params(201, '주문하기'), headers }));
}

/** 실패 비율의 기준을 결과 파일과 같게 한다. k6는 기본으로 200~399를 모두 성공으로 본다. */
function params(status, name) {
  return { tags: { name }, responseCallback: http.expectedStatuses(status) };
}

function expectStatus(status, response) {
  check(response, { '성공 응답': (r) => r.status === status });
}

function pick(values) {
  return values[Math.floor(Math.random() * values.length)];
}

function post(url, body) {
  return ['POST', url, JSON.stringify(body), { headers: JSON_HEADERS, tags: { name: '준비' } }];
}

function created(response) {
  if (response.status !== 201) throw new Error(`준비 데이터를 만들지 못했습니다. ${response.status} ${response.body}`);
  return response.json('data');
}
