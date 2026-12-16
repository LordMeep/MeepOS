#!/usr/bin/env python3
"""Posts every push to the private #dev-log channel on the MeepOS Discord.
Needs the repository secret DISCORD_BOT_TOKEN. DRY_RUN=1 prints instead of posting."""
import json, os, sys, urllib.request, urllib.error

DEVLOG = "1582569831805489253"
ACCENT = 0x6C7BF5
DRY = os.environ.get("DRY_RUN") == "1"


def send(body):
    if DRY:
        print(json.dumps(body, indent=2, ensure_ascii=False))
        return
    req = urllib.request.Request(f"https://discord.com/api/v10/channels/{DEVLOG}/messages", method="POST",
                                 data=json.dumps(body).encode(),
                                 headers={"Authorization": "Bot " + os.environ["DISCORD_BOT_TOKEN"],
                                          "Content-Type": "application/json",
                                          "User-Agent": "MeepOSDevlog (https://meepos.org, 1.0)"})
    try:
        urllib.request.urlopen(req).read()
    except urllib.error.HTTPError as e:
        sys.exit(f"Discord said {e.code}: {e.read().decode()}")


def main():
    ev = json.load(open(os.environ["GITHUB_EVENT_PATH"]))
    commits = ev.get("commits") or []
    if not commits:
        return
    branch = ev["ref"].rsplit("/", 1)[-1]
    lines = []
    for c in commits:
        first = c["message"].splitlines()[0]
        if len(first) > 100:
            first = first[:97] + "…"
        lines.append(f"[`{c['id'][:7]}`]({c['url']}) {first}")
    text = "\n".join(lines)
    if len(text) > 3900:
        text = text[:3900].rsplit("\n", 1)[0] + f"\n… and more"
    n = len(commits)
    send({
        "allowed_mentions": {"parse": []},
        "embeds": [{
            "title": f"{n} commit{'s' if n != 1 else ''} to {ev['repository']['name']}/{branch}",
            "url": ev.get("compare"),
            "description": text,
            "color": ACCENT,
            "author": {"name": ev.get("pusher", {}).get("name", "")},
            "timestamp": ev["head_commit"]["timestamp"] if ev.get("head_commit") else None,
        }],
    })


if __name__ == "__main__":
    main()
