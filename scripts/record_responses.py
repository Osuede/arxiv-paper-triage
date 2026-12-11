"""Records the demo: sends every request in requests.http, in order, to the running system and
writes each request with its real response to a Markdown file.

Needs Python 3 (standard library only). Kafka and both services must already be running:
    docker compose up -d --wait
    java -jar collector-service/target/collector-service-0.0.1-SNAPSHOT.jar
    java -jar ranker-service/target/ranker-service-0.0.1-SNAPSHOT.jar

Run from the repository root, for example:
    python scripts/record_responses.py docs/responses-after-refactor.md --title "Demo responses after the refactor"
Add --collector-log FILE and --ranker-log FILE (the services' console output) to append the log
lines that show the fetch, the scoring and the announcements.

Request 3 calls the real arXiv API, so record at most once every 3 seconds. The step numbers below
must match the numbered headings in requests.http.
"""
import argparse
import http.client
import json
import re
import subprocess
import time
from datetime import datetime, timezone
from urllib.parse import urlsplit

FETCH = 3          # the real arXiv call; its "published" count is awaited before FIRST_LISTING
RATE_LIMITED = 4   # sent straight after FETCH
FIRST_LISTING = 5  # its first paperId replaces the id in GET_BY_ID
GET_BY_ID = 9
SHOWN_HEADERS = ("Content-Type", "Retry-After", "Allow")
LOG_LINES = re.compile(r"Fetch .*published|Stored paper|already stored|Re-scored|Relevant paper|moves to")


def parse(path):
    """Reads the @variables and the '### N. title' requests of a REST Client file."""
    text = open(path, encoding="utf-8").read()
    variables = dict(re.findall(r"^@(\w+)\s*=\s*(\S+)\s*$", text, re.M))
    requests = []
    for block in re.split(r"^### ", text, flags=re.M)[1:]:
        lines = block.split("\n")
        title = lines[0].strip()
        rest = lines[1:]
        while rest and (rest[0].startswith("#") or not rest[0].strip()):
            rest.pop(0)  # comments and blank lines before the request line
        method, url = rest[0].split(" ", 1)
        headers, i = {}, 1
        while i < len(rest) and rest[i].strip():
            name, value = rest[i].split(":", 1)
            headers[name.strip()] = value.strip()
            i += 1
        body = "\n".join(rest[i:]).strip()
        for name, value in variables.items():
            url = url.replace("{{" + name + "}}", value)
        requests.append({"number": int(title.split(".")[0]), "title": title, "method": method,
                         "url": url.strip(), "headers": headers, "body": body})
    return variables, requests


def send(method, url, headers=None, body=""):
    parts = urlsplit(url)
    connection = http.client.HTTPConnection(parts.hostname, parts.port, timeout=30)
    target = parts.path + ("?" + parts.query if parts.query else "")
    connection.request(method, target, body=body.encode("utf-8") if body else None, headers=headers or {})
    response = connection.getresponse()
    result = (response.status, response.reason, response.getheaders(), response.read().decode("utf-8"))
    connection.close()
    return result


def wait_until_ranker_has(count, ranker, seconds=30):
    """Not recorded: gives the ranker's Kafka consumer time to store the fetched papers."""
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        status, _, _, data = send("GET", ranker + "/api/papers?limit=100")
        if status == 200 and len(json.loads(data)) >= count:
            return
        time.sleep(0.2)
    raise SystemExit("The ranker did not store %d papers within %d s" % (count, seconds))


def pretty(body):
    try:
        return json.dumps(json.loads(body), indent=2, ensure_ascii=False)
    except ValueError:
        return body


def section(request, status, reason, headers, data):
    lines = [request["method"] + " " + request["url"]]
    lines += ["%s: %s" % item for item in request["headers"].items()]
    if request["body"]:
        lines += ["", request["body"]]
    answer = [("HTTP/1.1 %d %s" % (status, reason)).rstrip()]
    answer += ["%s: %s" % (name, value) for name, value in headers if name in SHOWN_HEADERS]
    if data:
        answer += ["", pretty(data)]
    return ("## %s\n\n**Request**\n\n```http\n%s\n```\n\n**Response**\n\n```http\n%s\n```\n"
            % (request["title"], "\n".join(lines), "\n".join(answer)))


def log_lines(path):
    """Keeps time, thread, class and message of the interesting lines of a Spring Boot console log."""
    kept = []
    for line in open(path, encoding="utf-8", errors="replace"):
        match = re.match(r"\S+T(\d\d:\d\d:\d\d\.\d+)\S*\s+\w+\s+\d+ --- \[[^\]]+\] \[\s*([^\]]+)\] (\S+)\s+: (.*)",
                         line.rstrip("\n"))
        if match and LOG_LINES.search(match.group(4)):
            time_of_day, thread, logger, message = match.groups()
            kept.append("%s [%s] %s: %s" % (time_of_day, thread.strip(), logger.split(".")[-1], message))
    return "\n".join(kept)


def commit():
    try:
        return subprocess.run(["git", "rev-parse", "--short", "HEAD"], capture_output=True, text=True,
                              check=True).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return "unknown"


def main():
    parser = argparse.ArgumentParser(description="Record the demo requests and their real responses.")
    parser.add_argument("output", help="Markdown file to write, for example docs/responses-after-refactor.md")
    parser.add_argument("--title", default="Demo responses", help="first heading of the file")
    parser.add_argument("--requests", default="requests.http", help="REST Client file to send")
    parser.add_argument("--collector-log", help="collector console output, for the log section")
    parser.add_argument("--ranker-log", help="ranker console output, for the log section")
    args = parser.parse_args()

    variables, requests = parse(args.requests)
    recorded_at = datetime.now(timezone.utc)
    sections, published, first_id, fetch_started, gap = [], 0, None, None, None
    for request in requests:
        number = request["number"]
        if number == FIRST_LISTING:
            wait_until_ranker_has(published, variables["ranker"])
        if number == GET_BY_ID and first_id:
            request["url"] = re.sub(r"/api/papers/[^/?]+$", "/api/papers/" + first_id, request["url"])
        started = time.monotonic()
        status, reason, headers, data = send(request["method"], request["url"], request["headers"], request["body"])
        if number == FETCH:
            fetch_started, published = started, json.loads(data)["published"]
        if number == RATE_LIMITED:
            gap = started - fetch_started
        if number == FIRST_LISTING:
            first_id = json.loads(data)[0]["paperId"]
        print("%2d %s %s -> %d" % (number, request["method"], request["url"], status))
        sections.append(section(request, status, reason, headers, data))

    header = """# {title}

Recorded on {date} at {time} UTC by sending the requests in [{requests}](../{requests}), in order,
to the running system (repository at commit {commit}).

How to read this record:

- **arXiv data changes over time.** The papers, ids, titles, authors and scores below are what
  arXiv returned on {date}. The same requests sent later give other papers, so other ids and
  scores.
- Request {fetch} is the only call to arXiv. Request {limited} was sent {gap:.1f} s after it started;
  the error requests on the collector are refused before arXiv would be called.
- `fetchId` is a new random UUID on every fetch. `Retry-After` depends on how soon after the fetch
  request {limited} is sent.
- The ranker reads the papers from Kafka in the background. Before request {listing} the recording
  waited, without recording, until the ranker had stored the {published} published papers.
- Request {by_id} uses the first paper id in response {listing}.
- Responses show the status line and the `Content-Type`, `Retry-After` and `Allow` headers. The
  transport headers (`Date`, `Connection`, `Keep-Alive`, `Transfer-Encoding`, `Vary`) are left
  out. Spring sends no reason phrase, so each status line ends with the code. JSON bodies are
  pretty-printed here; the services send them on one line.
""".format(title=args.title, date=recorded_at.strftime("%Y-%m-%d"), time=recorded_at.strftime("%H:%M"),
           requests=args.requests, commit=commit(), fetch=FETCH, limited=RATE_LIMITED, gap=gap or 0.0,
           listing=FIRST_LISTING, published=published, by_id=GET_BY_ID)
    text = header + "\n" + "\n".join(sections)
    if args.collector_log or args.ranker_log:
        text += "\n## Log lines from the run\n\nNot a request: the log lines that show the fetch, the scoring and the\n"
        text += "announcements, shortened to local time, thread, class and message.\n"
        for name, path in (("Collector", args.collector_log), ("Ranker", args.ranker_log)):
            if path:
                text += "\n%s:\n\n```text\n%s\n```\n" % (name, log_lines(path))
    with open(args.output, "w", encoding="utf-8", newline="\n") as out:
        out.write(text)
    print("wrote", args.output)


if __name__ == "__main__":
    main()
