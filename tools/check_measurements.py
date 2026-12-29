"""Offline audit for exported Velocity 5.3 JSON. Does not print network names."""
import json
import math
from pathlib import Path
from statistics import median
import sys


def check(equal, reason):
    if not equal:
        raise ValueError(reason)


def timing(log):
    replies = [x for x in log if x is not None]
    differences = [abs(a - b) for a, b in zip(log, log[1:])
                   if a is not None and b is not None]
    return (median(replies) if len(replies) >= 3 else None,
            median(differences) if len(differences) >= 3 else None)


def audit(row):
    quick = row["lowData"]
    log = row["idleLog"].copy()
    check([x for x in log if x is not None] == row["idle"], "idle sequence")
    totals = 0
    print(row["time"], "Quick" if quick else "Full", "idle ms and jitter", timing(log))
    for phase, limit in (("down", 384), ("up", 192)):
        result = row[phase]
        stats = result["stats"]
        size, duration = stats["measuredBytes"], stats["durationNs"]
        check(size > 0 and duration > 0, "invalid numerator or duration")
        rate = size * 8000 / duration
        steady = stats.get("steady")
        if steady:
            start, end = steady["from"], steady["until"]
            check(phase == "down" and not quick, "unexpected steady interval")
            check(1_000_000_000 <= start["ns"] <= end["ns"] <= duration, "steady clock")
            check(0 <= start["bytes"] < end["bytes"] <= size, "steady byte range")
            span = end["ns"] - start["ns"]
            check(span >= 2_000_000_000, "insufficient sample")
            rate = (end["bytes"] - start["bytes"]) * 8000 / span
        check(math.isclose(rate, result["rate"], rel_tol=1e-9), "rate mismatch")
        total = size + stats["warmBytes"]
        cap = (6 if quick else limit) * 1_000_000
        if phase == "down" and (row.get("stations") or {}).get("name"):
            cap = (5 if quick else 366) * 1048576
        check(total <= cap and stats["capped"] == (total == cap), "payload cap")
        totals += total
        log.extend(stats["probes"])
        delay, jitter = timing(stats["probes"])
        check(result.get("loaded") == delay, "loaded delay")
        print(phase, round(rate, 3), "Mbps", round(duration/1e9, 3), "s",
              "delay", delay, "jitter", jitter, "ms", "cap" if total == cap else "time")
    check(log == row["probeLog"], "phase boundary or probe order")
    samples = row.get("timings", {}).get("readings", [])
    if samples:
        check(len(samples) == len(log), "timing length")
        adjusted = all(x is None or x.get("processingMs") is not None for x in samples)
        for sample, value in zip(samples, log):
            if sample is None:
                check(value is None, "failed probe")
                continue
            cost = sample["processingMs"] if adjusted else 0
            check(0 <= cost < sample["httpMs"], "server time")
            check(math.isclose(sample["httpMs"] - cost, value), "probe estimate")
    check(totals == row["bytes"], "byte accounting")


if __name__ == "__main__":
    rows = json.loads(Path(sys.argv[1]).read_text())
    check(bool(rows), "no tests in export")
    for row in rows:
        audit(row)
    print(len(rows), "records checked")
