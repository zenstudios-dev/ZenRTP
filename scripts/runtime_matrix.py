#!/usr/bin/env python3
"""Discover official releases and pin server builds. Optional isolated startup smoke checks.

Requires network, Python 3, and Java 21/25. This checks startup/console commands;
player-driven acceptance scenarios are documented in docs/COMPATIBILITY.md.
"""
import argparse
import hashlib
import json
from pathlib import Path
import queue
import re
import shutil
import subprocess
import threading
import time
import urllib.error
import urllib.request

USER_AGENT = 'ZenRTP/1.2.0 (https://github.com/maybeizen/zenrtp)'
FILL = 'https://fill.papermc.io/v3/projects'


def fetch(url):
    request = urllib.request.Request(url, headers={'User-Agent': USER_AGENT})
    with urllib.request.urlopen(request, timeout=60) as response:
        return response.read()


def data(url):
    return json.loads(fetch(url))


def in_range(version):
    return re.fullmatch(r'(1\.21(?:\.\d+)?|26\.[123](?:\.\d+)?)', version) is not None


def discover():
    releases = [v['id'] for v in data('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')['versions']
                if v['type'] == 'release' and in_range(v['id'])]
    catalogs = {}
    for project in ('paper', 'folia'):
        try:
            groups = data(f'{FILL}/{project}')['versions']
            catalogs[project] = {version for versions in groups.values() for version in versions}
        except Exception as error:
            catalogs[project] = str(error)
    try:
        catalogs['purpur'] = set(data('https://api.purpurmc.org/v2/purpur')['versions'])
    except Exception as error:
        catalogs['purpur'] = str(error)
    rows = []
    for version in reversed(releases):
        for project in ('paper', 'purpur', 'folia'):
            row = dict(project=project, version=version, status='unverified', build=None)
            try:
                if isinstance(catalogs[project], str):
                    row.update(status='catalog-error', error=catalogs[project])
                elif version not in catalogs[project]:
                    row['status'] = 'unavailable'
                elif project == 'purpur':
                    build = data(f'https://api.purpurmc.org/v2/purpur/{version}/latest')
                    row.update(build=build['build'], url=f"https://api.purpurmc.org/v2/purpur/{version}/{build['build']}/download")
                else:
                    builds = data(f'{FILL}/{project}/versions/{version}/builds')
                    if isinstance(builds, dict): builds = builds['builds']
                    build = max(builds, key=lambda b: b['id'])
                    download = build['downloads']['server:default']
                    row.update(build=build['id'], url=download['url'], sha256=download.get('checksums', {}).get('sha256'))
            except urllib.error.HTTPError as error:
                row.update(status='unavailable' if error.code == 404 else 'catalog-error', error=str(error))
            except Exception as error:
                row.update(status='catalog-error', error=str(error))
            rows.append(row)
    return rows


def smoke(row, args, root):
    case = root / f"{row['project']}-{row['version']}"
    case.mkdir(parents=True, exist_ok=True)
    jar = case / 'server.jar'
    if row.get('url'):
        if not jar.exists(): jar.write_bytes(fetch(row['url']))
    else:
        return
    digest = hashlib.sha256(jar.read_bytes()).hexdigest()
    if row.get('sha256') and row['sha256'] != digest: raise RuntimeError('Server checksum mismatch')
    row['sha256'] = digest
    row['plugin_sha256'] = hashlib.sha256(Path(args.plugin).read_bytes()).hexdigest()
    plugins = case / 'plugins'
    plugins.mkdir(exist_ok=True)
    shutil.copyfile(args.plugin, plugins / 'ZenRTP.jar')
    # Explicit command-line acknowledgement is required before writing the server EULA setting.
    (case / 'eula.txt').write_text('eula=true\n')
    (case / 'server.properties').write_text(f'server-ip=127.0.0.1\nserver-port={args.port}\nonline-mode=false\nview-distance=2\nsimulation-distance=2\nspawn-protection=0\nlevel-type=minecraft:flat\ngenerate-structures=false\n')
    (plugins / 'bStats').mkdir(exist_ok=True)
    (plugins / 'bStats' / 'config.yml').write_text('enabled: false\n')
    java = args.java25 if row['version'].startswith('26.') else args.java21
    row['java'] = java
    process = subprocess.Popen([java, '-Xms256M', '-Xmx1536M', '-jar', 'server.jar', '--nogui'],
                               cwd=case, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    lines = queue.Queue()
    def reader():
        for line in process.stdout: lines.put(line)
    threading.Thread(target=reader, daemon=True).start()
    ready, enabled, reloaded, errors, sent = False, False, False, [], False
    deadline = time.monotonic() + args.timeout
    with (case / 'smoke.log').open('w') as log:
        while time.monotonic() < deadline:
            try: line = lines.get(timeout=0.25)
            except queue.Empty:
                if process.poll() is not None: break
                continue
            log.write(line); log.flush()
            enabled |= 'ZenRTP v1.2.0-alpha.1+mc1.21-26.3 has been enabled!' in line
            ready |= 'Done (' in line
            reloaded |= 'Configuration has been reloaded successfully' in line
            if any(token in line for token in ('Error occurred while enabling ZenRTP', 'Could not load', 'IllegalPluginAccessException', 'Server API failed:', 'NoClassDefFoundError', 'UnsupportedClassVersionError')):
                errors.append(line.strip())
            if ready and enabled and not sent:
                process.stdin.write('version ZenRTP\nrtp\nrtpo\nzenrtp reload\n'); process.stdin.flush(); sent = True
            if reloaded: break
    if process.poll() is None:
        try: process.stdin.write('stop\n'); process.stdin.flush(); process.wait(timeout=45)
        except (BrokenPipeError, subprocess.TimeoutExpired): process.kill(); process.wait()
    # Include shutdown diagnostics too.
    with (case / 'smoke.log').open('a') as log:
        while not lines.empty():
            line = lines.get(); log.write(line)
            if 'Error occurred while disabling ZenRTP' in line: errors.append(line.strip())
    row.update(status='startup-smoke-pass' if ready and enabled and reloaded and not errors and process.returncode == 0 else 'startup-smoke-fail',
               exit_code=process.returncode, errors=errors, log=str(case / 'smoke.log'), player_scenarios='unverified')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output', default='build/runtime-matrix')
    parser.add_argument('--refresh', action='store_true')
    parser.add_argument('--run', nargs='*', help='project@version selectors; empty means every available combination')
    parser.add_argument('--accept-eula', action='store_true')
    parser.add_argument('--plugin', default='build/libs/ZenRTP-v1.2.0-alpha.1+mc1.21-26.3.jar')
    parser.add_argument('--java21', default='java')
    parser.add_argument('--java25', default='java')
    parser.add_argument('--timeout', type=int, default=300)
    parser.add_argument('--port', type=int, default=25589)
    args = parser.parse_args()
    root = Path(args.output).resolve(); root.mkdir(parents=True, exist_ok=True)
    manifest = root / 'matrix.json'
    rows = discover() if args.refresh or not manifest.exists() else json.loads(manifest.read_text())
    manifest.write_text(json.dumps(rows, indent=2) + '\n')
    if args.run is not None:
        if not args.accept_eula: parser.error('--run requires --accept-eula (https://aka.ms/MinecraftEULA)')
        for row in rows:
            if args.run and f"{row['project']}@{row['version']}" not in args.run: continue
            try: smoke(row, args, root)
            except Exception as error: row.update(status='startup-smoke-error', error=str(error))
            manifest.write_text(json.dumps(rows, indent=2) + '\n')
            print(row['project'], row['version'], row['build'], row['status'], flush=True)
    print(manifest)
    if args.run is not None and any(row['status'] in ('startup-smoke-fail', 'startup-smoke-error') for row in rows):
        raise SystemExit(1)

if __name__ == '__main__': main()
