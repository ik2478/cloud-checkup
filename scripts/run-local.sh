#!/usr/bin/env bash
# Starts the tools MCP server (:8081), waits until it's ready, then starts the agent (:8080).
# Ctrl+C stops both.
#
# Usage:
#   AWS_PROFILE=my-profile scripts/run-local.sh
#
# Optional: AWS_REGION (default us-east-1), BEDROCK_MODEL_ID. Logs go to build/run-logs/.
#What it does:
# 1. Checks first. It stops with a clear message if port 8080 or 8081 is already in use, or if your AWS credentials don't work (via aws sts get-caller-identity).
# 2. Starts the tools server with ./gradlew :tools:bootRun and waits until /actuator/health/readiness returns UP.
# 3. Then starts the agent, because the agent connects to the MCP server when it starts. If the agent came up before the tools server, it would fail.
# 4. Prints the URL, http://localhost:8080, and keeps running.
# 5. Stops both on Ctrl+C. If either service crashes, it stops the other one and tells you to check the logs.

set -euo pipefail

cd "$(dirname "$0")/.."

TOOLS_PORT=8081
AGENT_PORT=8080
STARTUP_TIMEOUT=180   # seconds per service; the first run compiles and downloads dependencies
LOG_DIR=build/run-logs
export AWS_REGION="${AWS_REGION:-us-east-1}"

tools_pid=""
agent_pid=""

log() { printf '\033[1m==> %s\033[0m\n' "$*"; }
fail() { printf '\033[31mError: %s\033[0m\n' "$*" >&2; exit 1; }

port_in_use() { lsof -ti "tcp:$1" -sTCP:LISTEN >/dev/null 2>&1; }

stop_all() {
  trap - INT TERM EXIT
  log "Stopping services"
  for pid in "$agent_pid" "$tools_pid"; do
    [ -n "$pid" ] && kill "$pid" 2>/dev/null || true
  done
  sleep 2
  # bootRun runs each app inside the Gradle daemon, so stopping Gradle doesn't always stop the app.
  # The ports were free at startup, so anything still listening on them is ours.
  for port in "$AGENT_PORT" "$TOOLS_PORT"; do
    lsof -ti "tcp:$port" -sTCP:LISTEN 2>/dev/null | xargs kill 2>/dev/null || true
  done
}

# Waits for a service's readiness endpoint. Exits with its log tail if the service dies or times out.
wait_ready() {
  local name=$1 port=$2 pid=$3 logfile=$4
  local url="http://localhost:$port/actuator/health/readiness"
  local waited=0
  until curl -sf "$url" >/dev/null 2>&1; do
    if ! kill -0 "$pid" 2>/dev/null; then
      tail -30 "$logfile" >&2
      fail "$name stopped during startup. Full log: $logfile"
    fi
    if [ "$waited" -ge "$STARTUP_TIMEOUT" ]; then
      tail -30 "$logfile" >&2
      fail "$name wasn't ready after ${STARTUP_TIMEOUT}s. Full log: $logfile"
    fi
    sleep 2
    waited=$((waited + 2))
  done
  log "$name is ready on :$port"
}

# --- Checks -------------------------------------------------------------------

for port in "$TOOLS_PORT" "$AGENT_PORT"; do
  port_in_use "$port" && fail "port $port is already in use. Stop whatever runs there first (lsof -i :$port)."
done

if [ -z "${AWS_PROFILE:-}" ]; then
  log "AWS_PROFILE isn't set. Using the default AWS credential chain."
fi

if command -v aws >/dev/null 2>&1; then
  aws sts get-caller-identity --query Arn --output text >/dev/null 2>&1 \
    || fail "AWS credentials don't work. Run 'aws sso login' or check AWS_PROFILE."
fi

mkdir -p "$LOG_DIR"
trap 'stop_all; exit 130' INT TERM
trap stop_all EXIT

# --- Start --------------------------------------------------------------------

log "Starting tools server (log: $LOG_DIR/tools.log)"
./gradlew :tools:bootRun >"$LOG_DIR/tools.log" 2>&1 &
tools_pid=$!
wait_ready "tools" "$TOOLS_PORT" "$tools_pid" "$LOG_DIR/tools.log"

# Start the agent after the tools server is ready: the agent connects to the MCP server at startup.
log "Starting agent (log: $LOG_DIR/agent.log)"
TOOLS_URL="http://localhost:$TOOLS_PORT" ./gradlew :agent:bootRun >"$LOG_DIR/agent.log" 2>&1 &
agent_pid=$!
wait_ready "agent" "$AGENT_PORT" "$agent_pid" "$LOG_DIR/agent.log"

log "Open http://localhost:$AGENT_PORT  (Ctrl+C stops both services)"

# Keep running until either service exits or you press Ctrl+C.
while kill -0 "$tools_pid" 2>/dev/null && kill -0 "$agent_pid" 2>/dev/null; do
  sleep 2
done
fail "a service stopped. Check $LOG_DIR/ for details."
