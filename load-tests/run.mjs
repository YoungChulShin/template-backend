// 구현 하나를 컨테이너로 새로 띄우고 같은 조건으로 성능을 재서 results/에 남긴다.
// 사용법: node run.mjs springboot-java
import { execFileSync, spawn } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs';
import { request } from 'node:http';
import { cpus, tmpdir } from 'node:os';
import { basename, join, resolve } from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';

const here = import.meta.dirname;
const root = resolve(here, '..');
const implementation = basename(process.argv[2] ?? '');
const compose = join(root, implementation, 'compose.yaml');
if (!implementation || !existsSync(compose)) {
  console.error('사용법: node run.mjs {구현 폴더}. 구현 폴더에 compose.yaml이 있어야 합니다.');
  process.exit(1);
}

const prometheus = process.env.PROMETHEUS_URL ?? 'http://127.0.0.1:19090';
const seconds = Number(process.env.DURATION_SECONDS ?? 30);
const repeats = Number(process.env.REPEATS ?? 3);
const warmupSeconds = Number(process.env.WARMUP_SECONDS ?? 60);
const users = Number(process.env.VUS ?? 50);
const rate = Number(process.env.RATE ?? 300);
if (!(seconds >= 5)) throw new Error('CPU를 재려면 DURATION_SECONDS가 5 이상이어야 합니다.');
if (!(repeats >= 1)) throw new Error('REPEATS는 1 이상이어야 합니다.');

const services = ['member-service', 'commerce-service'];
/** 서비스의 주소와 컨테이너는 띄운 뒤 Compose에서 읽는다. */
const urls = {};
const labels = { 'product-detail': '상품 상세 조회', 'product-list': '상품 목록 조회', 'place-order': '주문하기', mixed: '섞어서(조회 90%, 주문 10%)' };
const work = mkdtempSync(join(tmpdir(), 'load-test-'));

const docker = (...args) => execFileSync('docker', args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
const infra = join(root, 'infra', 'compose.yaml');
const infraProject = process.env.LOAD_INFRA_PROJECT ?? 'template-backend-infra';
const infraContainer = (service) => docker('compose', '-p', infraProject, '-f', infra, 'ps', '-q', service);
const containers = {
  mysql: process.env.LOAD_MYSQL_CONTAINER ?? infraContainer('mysql'),
  redis: process.env.LOAD_REDIS_CONTAINER ?? infraContainer('redis'),
};
if (!containers.mysql || !containers.redis) {
  throw new Error('공용 MySQL과 Redis를 먼저 실행해 주세요.');
}
const median = (values) => [...values].sort((a, b) => a - b)[Math.floor(values.length / 2)];

const dockerHost = process.env.DOCKER_HOST ?? docker('context', 'inspect', '-f', '{{.Endpoints.docker.Host}}');
if (!dockerHost.startsWith('unix://')) throw new Error(`이 컴퓨터의 Docker에서만 잴 수 있습니다: ${dockerHost}`);

/** 컨테이너가 지금까지 쓴 CPU 시간(초)과 지금 쓰는 메모리. docker stats와 같은 값을 쓴다. */
function readUsage(container) {
  return new Promise((done, fail) => {
    request({ socketPath: dockerHost.slice('unix://'.length), path: `/containers/${container}/stats?stream=false&one-shot=true` }, (response) => {
      let body = '';
      response.on('data', (chunk) => (body += chunk));
      response.on('end', () => {
        if (response.statusCode !== 200) return fail(new Error(`${container}의 사용량을 읽지 못했습니다. ${body}`));
        try {
          const stats = JSON.parse(body);
          const cpu = stats.cpu_stats?.cpu_usage?.total_usage;
          const memory = stats.memory_stats?.usage;
          if (!Number.isFinite(cpu) || !Number.isFinite(memory)) {
            throw new Error('컨테이너가 실행 중인지 확인해 주세요.');
          }
          done({ at: Date.now(), cpu: cpu / 1e9, memory: memory - (stats.memory_stats.stats?.inactive_file ?? 0) });
        } catch (error) {
          fail(new Error(`${container}의 사용량을 읽지 못했습니다.`, { cause: error }));
        }
      });
    })
      .on('error', fail)
      .end();
  });
}

/** 작업이 끝날 때까지 1초마다 사용량을 읽는다. 읽지 못하면 작업도 멈춘다. */
async function withUsage(task) {
  const samples = Object.fromEntries(Object.keys(containers).map((name) => [name, []]));
  const controller = new AbortController();
  let running = true;
  let samplingError;
  const sampling = (async () => {
    while (running) {
      await Promise.all(Object.entries(containers).map(async ([name, container]) => samples[name].push(await readUsage(container))));
      await sleep(1000);
    }
  })().catch((error) => {
    samplingError = error;
    controller.abort();
  });

  let result;
  try {
    result = await task(controller.signal);
  } catch (error) {
    throw samplingError ?? error;
  } finally {
    running = false;
    await sampling;
  }
  if (samplingError) throw samplingError;
  return { result, samples };
}

async function start(service) {
  docker('compose', '-f', compose, 'up', '-d', '--force-recreate', '--no-deps', service);
  containers[service] = docker('compose', '-f', compose, 'ps', '-q', service);
  urls[service] = `http://${docker('compose', '-f', compose, 'port', service, '8080')}`;
  const startedAt = Date.parse(docker('inspect', '-f', '{{.State.StartedAt}}', containers[service]));
  for (;;) {
    const ready = await fetch(`${urls[service]}/actuator/health/readiness`).then((r) => r.ok, () => false);
    const elapsed = (Date.now() - startedAt) / 1000;
    if (ready) return elapsed;
    if (elapsed > 120) throw new Error(`${service}가 시작되지 않았습니다.`);
    await sleep(20);
  }
}

const monitored = await fetch(`${prometheus}/-/ready`).then((r) => r.ok, () => false);
if (!monitored) console.log('Prometheus가 없어 Grafana에는 표시하지 않습니다. 결과 파일은 그대로 만듭니다.');

async function k6(scenario, env, signal) {
  const summary = join(work, 'summary.json');
  const variables = { SCENARIO: scenario, IMPLEMENTATION: implementation, MEMBER_URL: urls['member-service'], COMMERCE_URL: urls['commerce-service'], ...env };
  const child = spawn(
    'k6',
    ['run', '--quiet', '--include-system-env-vars=false', ...(monitored ? ['-o', 'experimental-prometheus-rw'] : []), '--summary-export', summary, ...Object.entries(variables).flatMap(([k, v]) => ['-e', `${k}=${v}`]), join(here, 'scenarios.js')],
    { stdio: ['ignore', 'pipe', 'pipe'], env: { ...process.env, K6_PROMETHEUS_RW_SERVER_URL: `${prometheus}/api/v1/write`, K6_PROMETHEUS_RW_TREND_STATS: 'p(50),p(95),p(99)', K6_PROMETHEUS_RW_STALE_MARKERS: 'true' }, signal },
  );
  let output = '';
  child.stdout.on('data', (chunk) => (output += chunk));
  child.stderr.on('data', (chunk) => (output += chunk));
  const status = await new Promise((done, fail) => child.on('close', done).on('error', fail));
  if (status !== 0) throw new Error(`k6가 실패했습니다.\n${output}`);
  return { ...JSON.parse(readFileSync(summary, 'utf8')).metrics, startedAt: Number(output.match(/LOAD_STARTED_AT=(\d+)/)?.[1]) };
}

async function measure(scenario, env) {
  const { result: metrics, samples } = await withUsage((signal) => k6(scenario, { DURATION: `${seconds}s`, ...env }, signal));

  // 준비 요청과, 시간이 끝난 뒤 남은 응답을 기다리는 구간은 뺀다.
  const usage = {};
  for (const [name, all] of Object.entries(samples)) {
    const during = all.filter((sample) => sample.at >= metrics.startedAt && sample.at <= metrics.startedAt + seconds * 1000);
    if (during.length < 2) throw new Error(`${name}의 사용량을 충분히 읽지 못했습니다.`);
    const last = during.at(-1);
    usage[name] = { cpu: (last.cpu - during[0].cpu) / ((last.at - during[0].at) / 1000), memory: Math.max(...during.map((sample) => sample.memory)) };
  }
  const duration = metrics['http_req_duration{scenario:load}'];
  const { passes, fails } = metrics.checks;
  await sleep(3000);
  return { throughput: passes / seconds, p50: duration['p(50)'], p95: duration['p(95)'], p99: duration['p(99)'], requests: passes + fails, failed: fails, dropped: metrics.dropped_iterations?.count ?? 0, usage };
}

/** 성능은 기준 값(처리량, 부하를 고정하면 p95)이 가운데인 회차의 값을 쓴다. 실패는 한 회차에만 있어도 드러나도록 모든 회차를 더한다. */
async function repeat(title, scenario, env, criterion) {
  const runs = [];
  for (let i = 1; i <= repeats; i++) {
    const run = await measure(scenario, env);
    console.log(`${title} ${i}/${repeats}: ${run.throughput.toFixed(0)}건/초, p95 ${run.p95.toFixed(1)}ms, 실패 ${run.failed}건`);
    runs.push(run);
  }
  const middle = median(runs.map((run) => run[criterion]));
  const sum = (key) => runs.reduce((total, run) => total + run[key], 0);
  return { ...runs.find((run) => run[criterion] === middle), requests: sum('requests'), failed: sum('failed'), dropped: sum('dropped'), throughputRange: [Math.min(...runs.map((r) => r.throughput)), Math.max(...runs.map((r) => r.throughput))] };
}

const startup = {};
for (const service of services) startup[service] = await start(service);
console.log('시작 시간(초)', startup);
await sleep(15000);
const idle = {};
for (const service of services) idle[service] = (await readUsage(containers[service])).memory;

console.log(`예열 ${warmupSeconds}초`);
const warmup = (await k6('mixed', { DURATION: `${warmupSeconds}s`, VUS: users })).checks;
const warmupFailures = warmup.fails / (warmup.passes + warmup.fails);
console.log(`예열 중 실패 ${(warmupFailures * 100).toFixed(2)}%`);

const maximum = {};
for (const scenario of Object.keys(labels)) maximum[scenario] = await repeat(`최대 처리량 ${labels[scenario]}`, scenario, { VUS: users }, 'throughput');
const fixed = await repeat(`1초에 ${rate}건`, 'mixed', { RATE: rate }, 'p95');

const limits = docker('inspect', '-f', '{{.HostConfig.NanoCpus}} {{.HostConfig.Memory}}', containers['commerce-service']).split(' ').map(Number);
const environment = {
  date: new Date().toISOString(),
  commit: execFileSync('git', ['-C', here, 'rev-parse', '--short', 'HEAD'], { encoding: 'utf8' }).trim(),
  workingTreeChanges: execFileSync('git', ['-C', root, 'status', '--porcelain', '--', implementation, 'docs', 'load-tests'], { encoding: 'utf8' }).trim() !== '',
  machine: `${cpus()[0].model}, CPU ${cpus().length}개`,
  docker: `CPU ${docker('info', '-f', '{{.NCPU}}')}개, 메모리 ${(Number(docker('info', '-f', '{{.MemTotal}}')) / 2 ** 30).toFixed(0)}GB`,
  container: `CPU ${limits[0] / 1e9}개, 메모리 ${(limits[1] / 2 ** 30).toFixed(1)}GB`,
};

const mb = (bytes) => `${(bytes / 2 ** 20).toFixed(0)}MB`;
const row = (label, r) =>
  `| ${label} | ${r.throughput.toFixed(0)} (${r.throughputRange.map((v) => v.toFixed(0)).join('~')}) | ${r.p50.toFixed(1)} | ${r.p95.toFixed(1)} | ${r.p99.toFixed(1)} | ${r.failed ? `${r.failed}건 (${((r.failed / r.requests) * 100).toFixed(2)}%)` : '없음'} | ${r.usage['commerce-service'].cpu.toFixed(2)} | ${mb(r.usage['commerce-service'].memory)} | ${r.usage['member-service'].cpu.toFixed(2)} | ${r.usage.mysql.cpu.toFixed(2)} | ${r.usage.redis.cpu.toFixed(2)} |`;
const header = '| 시나리오 | 초당 처리 (범위) | p50(ms) | p95(ms) | p99(ms) | 실패 | 상품·주문 CPU | 상품·주문 메모리 | 회원 CPU | MySQL CPU | Redis CPU |\n|---|---|---|---|---|---|---|---|---|---|---|';
const report = `# ${implementation} 부하 테스트 결과

\`run.mjs\`가 만든 파일이다. 직접 고치지 않는다.

- 측정: ${environment.date}, 커밋 ${environment.commit}${environment.workingTreeChanges ? " (커밋 전 변경 포함)" : ""}
- 컴퓨터: ${environment.machine}. Docker: ${environment.docker}. 서비스 컨테이너: ${environment.container}
- 예열 ${warmupSeconds}초 뒤 ${seconds}초씩 ${repeats}번 재서 처리량이 가운데인 회차를 적었다. 부하를 고정한 측정은 처리량이 같으므로 p95가 가운데인 회차를 적었다. 실패는 모든 회차를 더한 값이다.
- 시작하자마자 사용자 ${users}명이 몰린 예열 구간에서는 요청의 ${(warmupFailures * 100).toFixed(2)}%가 실패했다. 아래 표에는 넣지 않는다.

## 최대 처리량

사용자 ${users}명이 응답을 받자마자 다음 요청을 보낸다.

${header}
${Object.entries(maximum).map(([scenario, r]) => row(labels[scenario], r)).join('\n')}

## 같은 부하에서 쓰는 자원

섞은 시나리오를 1초에 ${rate}건으로 고정한다.${fixed.dropped ? ` 제때 보내지 못한 요청이 ${fixed.dropped}건 있어 이 부하를 감당하지 못했다.` : ''}

${header}
${row(labels.mixed, fixed)}

## 시작 시간과 메모리

| 서비스 | 시작 시간(초) | 요청 없을 때 메모리 |
|---|---|---|
${services.map((service) => `| ${service} | ${startup[service].toFixed(2)} | ${mb(idle[service])} |`).join('\n')}
`;

mkdirSync(join(here, 'results'), { recursive: true });
writeFileSync(join(here, 'results', `${implementation}.md`), report);
writeFileSync(join(here, 'results', `${implementation}.json`), JSON.stringify({ environment, settings: { seconds, repeats, warmupSeconds, users, rate }, startup, idle, warmupFailures, maximum, fixed }, null, 2) + '\n');
console.log(`\n${report}`);
