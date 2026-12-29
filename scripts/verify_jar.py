#!/usr/bin/env python3
"""Verify the actual distributable, including native Paper metadata and dependency boundaries."""
from pathlib import Path
import struct
import zipfile

version = 'v1.2.0-alpha.1+mc1.21-26.3'
jar = Path('build/libs') / f'ZenRTP-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    names = archive.namelist()
    assert 'plugin.yml' not in names
    metadata = archive.read('paper-plugin.yml').decode()
    for required in (f'version: {version}', "api-version: '1.21'", 'folia-supported: true'):
        assert required in metadata, required
    assert not any(name.startswith(('org/bukkit/', 'io/papermc/', 'net/milkbowl/', 'net/kyori/', 'me/maybeizen/ZenRTP/lib/')) for name in names)
    own = [name for name in names if name.startswith('me/maybeizen/ZenRTP/') and '/lib/' not in name and name.endswith('.class')]
    for name in own:
        assert struct.unpack('>H', archive.read(name)[6:8])[0] == 65, name
print(f'PASS: {jar} Paper descriptor, dependency boundaries, and {len(own)} Java 21 classes')
