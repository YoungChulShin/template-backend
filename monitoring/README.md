# 모니터링

DB와 Redis의 상태를 Prometheus로 모으고 Grafana로 본다. 서비스가 아니라 MySQL과 Redis에서 직접 읽으므로, 서비스 코드에 지표를 넣지 않아도 되고 어떤 구현을 실행해도 같은 화면을 쓴다.

1. 두 서비스의 `compose.yaml`로 MySQL과 Redis를 띄운다.
2. 이 폴더에서 실행한다.

   ```sh
   docker compose up -d
   ```

3. 대시보드는 `http://127.0.0.1:13000`, 수집 상태는 `http://127.0.0.1:19090/targets`에서 본다. 포트는 `GRAFANA_PORT`, `PROMETHEUS_PORT`로 바꾼다.

MySQL이나 Redis의 포트를 바꿨으면 같은 환경 변수(`MEMBER_MYSQL_PORT`, `COMMERCE_MYSQL_PORT`, `COMMERCE_REDIS_PORT`)를 설정하고 실행한다. 로컬 확인용이라 로그인 없이 볼 수 있고, `docker compose down`으로 끄면 모은 지표도 사라진다. 대시보드는 `grafana/dashboards/backend.json`에서 고친다.
