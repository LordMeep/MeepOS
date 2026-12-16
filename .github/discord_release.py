#!/usr/bin/env python3
"""Posts a GitHub release to the MeepOS Discord.

Full release  -> changelog post in #changelog + short note in #announcements (pings Updates)
Pre-release   -> note in #beta-testing (pings Tester)

Needs the repository secret DISCORD_BOT_TOKEN. DRY_RUN=1 prints instead of posting.
"""
import json, os, re, sys, urllib.request, urllib.error

CHANGELOG = "1582559821515985117"
ANNOUNCEMENTS = "1582559819355783198"
BETA = "1582559808081498244"
ROLE_UPDATES = "1582559768969482273"
ROLE_TESTER = "1582559767761780826"
ACCENT = 0x6C7BF5
API = "https://discord.com/api/v10"
DRY = os.environ.get("DRY_RUN") == "1"


def call(method, path, body=None):
    if DRY:
        print(method, path, json.dumps(body, indent=2, ensure_ascii=False) if body else "")
        return {"id": "0"}
    req = urllib.request.Request(API + path, method=method,
                                 data=json.dumps(body).encode() if body is not None else None,
                                 headers={"Authorization": "Bot " + os.environ["DISCORD_BOT_TOKEN"],
                                          "Content-Type": "application/json",
                                          "User-Agent": "MeepOSRelease (https://meepos.org, 1.0)"})
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read()
            return json.loads(raw) if raw else {}
    except urllib.error.HTTPError as e:
        sys.exit(f"{method} {path} failed: {e.code} {e.read().decode()}")


def post(channel, body, publish):
    msg = call("POST", f"/channels/{channel}/messages", body)
    if publish:  # push to servers that follow the announcement channel
        call("POST", f"/channels/{channel}/messages/{msg['id']}/crosspost")


def summary(text, limit=300):
    """First real paragraph of the release notes, without headings."""
    for block in re.split(r"\n\s*\n", text.strip()):
        lines = [l for l in block.splitlines() if not l.lstrip().startswith("#")]
        if lines:
            s = "\n".join(lines).strip()
            return s if len(s) <= limit else s[:limit].rsplit(" ", 1)[0] + " …"
    return ""


def main():
    rel = json.load(open(os.environ["GITHUB_EVENT_PATH"]))["release"]
    version = rel["tag_name"].lstrip("vV")
    title = rel.get("name") or f"MeepOS {version}"
    if version not in title:
        title = f"{title} ({version})"
    notes = (rel.get("body") or "No notes for this version.").replace("\r\n", "\n")
    url = rel["html_url"]
    jars = [a for a in rel.get("assets", []) if a["name"].endswith(".jar")]
    download = "\n".join(f"[{a['name']}]({a['browser_download_url']})" for a in jars) or f"[GitHub]({url})"
    when = rel.get("published_at")

    if rel.get("prerelease"):
        post(BETA, {
            "content": f"<@&{ROLE_TESTER}> a new test build is ready.",
            "allowed_mentions": {"roles": [ROLE_TESTER]},
            "embeds": [{"title": title, "url": url, "color": ACCENT, "description": notes[:3900],
                        "fields": [{"name": "Download", "value": download}], "timestamp": when}],
        }, publish=False)
        return

    post(CHANGELOG, {
        "allowed_mentions": {"parse": []},
        "embeds": [{"title": title, "url": url, "color": ACCENT, "description": notes[:3900],
                    "fields": [{"name": "Download", "value": download}],
                    "footer": {"text": "MeepOS · Calm by design"}, "timestamp": when}],
    }, publish=True)

    post(ANNOUNCEMENTS, {
        "content": f"<@&{ROLE_UPDATES}> **MeepOS {version} is out!**",
        "allowed_mentions": {"roles": [ROLE_UPDATES]},
        "embeds": [{"title": title, "url": url, "color": ACCENT,
                    "description": (summary(notes) + f"\n\nFull notes in <#{CHANGELOG}>").strip(),
                    "fields": [{"name": "Download", "value": download}], "timestamp": when}],
    }, publish=True)


if __name__ == "__main__":
    main()
