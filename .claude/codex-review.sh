#!/usr/bin/env bash
# Codex 리뷰를 실행하고(run), 리뷰하지 않은 코드를 Claude가 커밋하지 못하게 막는다(check, PreToolUse 훅).
# check는 답변을 마칠 때도 실행해, 모두 커밋했으면 리뷰 기록을 지운다.
set -euo pipefail

root=$(git -C "$(dirname "$0")" rev-parse --show-toplevel)
# 마지막 리뷰에 포함된 파일 목록. 커밋되지 않도록 .git에 둔다.
reviewed="$(git -C "$root" rev-parse --absolute-git-dir)/codex-reviewed"

# 커밋하지 않은 파일 중 리뷰할 파일. 문서와 사용자의 로컬 설정은 뺀다.
changed_code() {
    {
        git -C "$root" -c core.quotePath=false diff --name-only
        git -C "$root" -c core.quotePath=false diff --name-only --cached
        git -C "$root" -c core.quotePath=false ls-files --others --exclude-standard
    } | grep -vE '\.md$|^api-tests/environments/local\.yml$' | sort -u || true
}

case "${1:-}" in
run)
    files=$(changed_code)
    if [ -z "$files" ]; then
        echo '리뷰할 코드가 없습니다.'
        exit 0
    fi
    # 진행 과정은 표준 오류로 나오므로 파일에 남기고, 리뷰 결과만 출력한다.
    if ! (cd "$root" && codex review --uncommitted 2>"$reviewed.log"); then
        tail -20 "$reviewed.log" >&2
        echo 'Codex 리뷰를 끝내지 못했습니다.' >&2
        exit 1
    fi
    printf '%s\n' "$files" >"$reviewed"
    ;;
check)
    command=$(jq -r '.tool_input.command // ""')
    files=$(changed_code)
    # 모두 커밋했으면 기록을 지워, 다음 작업은 새로 리뷰하게 한다.
    if [ -z "$files" ]; then
        rm -f "$reviewed"
        exit 0
    fi
    # git commit은 줄의 처음이나 &&, ; 같은 구분자 뒤에 있을 때만 명령으로 본다.
    word="([^[:space:]\"']|\"[^\"]*\"|'[^']*')+"
    if ! grep -qE "(^|[;&|(])[[:space:]]*([A-Za-z_][A-Za-z0-9_]*=$word?[[:space:]]+)*git([[:space:]]+-$word([[:space:]]+$word)?)*[[:space:]]+commit([[:space:]]|\$)" <<<"$command"; then
        exit 0
    fi
    [ -f "$reviewed" ] || : >"$reviewed"
    missing=$(comm -23 <(printf '%s\n' "$files") "$reviewed")
    if [ -n "$missing" ]; then
        printf 'Codex 리뷰를 받지 않은 코드가 있어 커밋을 막았습니다. .claude/codex-review.sh run을 실행하고 지적을 확인한 뒤 다시 커밋하세요.\n%s\n' "$missing" >&2
        exit 2
    fi
    ;;
*)
    echo "사용법: $0 run|check" >&2
    exit 64
    ;;
esac
