"""Send a realistic mix of good and bad requests to the Quote API (Python 3, standard library only)."""
import argparse
import collections
import json
import random
import sys
import time
import urllib.error
import urllib.request


def post(body):
    return "/quotes", json.dumps(body).encode(), {"Content-Type": "application/json"}


# (weight, request factory); the weights are percentages of all requests at the default --error-ratio
MIX = [
    (60, lambda: ("/quotes/random", None, {})),
    (20, lambda: (f"/quotes/{random.choice([*range(1, 11), 999_999, 999_999])}", None, {})),  # 999999 -> 404
    (10, lambda: post({"text": "Know thyself", "author": "Socrates"})),
    (5, lambda: post({"text": "", "author": "nobody"})),  # -> 400
    (2, lambda: ("/quotes/abc", None, {})),  # -> 400
]


def next_request(error_ratio):
    if random.random() < error_ratio:
        return "/quotes/random", None, {"X-Simulate-Failure": "1"}  # -> 500
    weights, factories = zip(*MIX)
    return random.choices(factories, weights)[0]()


def send(base_url, path, body, headers):
    try:
        with urllib.request.urlopen(urllib.request.Request(base_url + path, body, headers), timeout=10) as response:
            return response.status
    except urllib.error.HTTPError as error:  # 4xx and 5xx are part of the plan
        return error.code


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")  # localhost tries IPv6 first: 2 s per request on Windows
    parser.add_argument("--requests", type=int, default=200)
    parser.add_argument("--error-ratio", type=float, default=0.03, help="share of simulated 500 errors")
    parser.add_argument("--delay", type=float, default=0.1, help="seconds between two requests")
    args = parser.parse_args()

    statuses = collections.Counter()
    for _ in range(args.requests):
        try:
            statuses[send(args.base_url, *next_request(args.error_ratio))] += 1
        except OSError as error:
            sys.exit(f"Cannot reach {args.base_url}: {error}")
        time.sleep(args.delay)

    for status, count in sorted(statuses.items()):
        print(f"{status}: {count}")


if __name__ == "__main__":
    main()
