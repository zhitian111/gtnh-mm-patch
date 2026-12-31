import hashlib
import sys
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

source, classes, output = map(Path, sys.argv[1:])
prefix = 'com/recursive_pineapple/matter_manipulator/common/building/'
changed = {prefix + name + '.class' for name in ('BlockAnalyzer', 'PendingBlock', 'PendingBuild', 'GTAnalysisResult')}
changed |= {prefix.removesuffix('building/') + name + '.class' for name in
            ('items/manipulator/MMState', 'items/manipulator/ItemMatterManipulator', 'networking/Messages')}
added = {prefix + name + '.class' for name in ('CopySupport', 'CalCopy', 'CalCopy$CalInventory', 'RedParts', 'RedParts$Part',
                                                    'StickInventory', 'StickInventory$Setting', 'BuildBatch', 'BuildBatch$Driver')}
updates = {p.relative_to(classes).as_posix(): p.read_bytes() for p in classes.rglob('*.class')}

def check(ok, message):
    if not ok:
        raise SystemExit(message)

check(set(updates) == added | changed, 'Unexpected class list: ' + str(set(updates)))
check(all(data[:4] == bytes.fromhex('cafebabe') and int.from_bytes(data[6:8], 'big') == 52 for data in updates.values()),
      'Expected Java 8 classes')
with ZipFile(source) as base:
    names = base.namelist()
    check(len(set(names)) == len(names) and not added.intersection(names), 'Duplicate entry')
    check(not any(n.upper().endswith(('.SF', '.RSA', '.DSA', '.EC')) for n in names), 'Signed jar')
    temp = output.with_suffix('.tmp')
    with ZipFile(temp, 'w', ZIP_DEFLATED, compresslevel=9) as out:
        for name in names + sorted(added):
            out.writestr(ZipInfo(name, (2025, 12, 23, 0, 0, 0)),
                         updates[name] if name in updates else base.read(name),
                         compress_type=ZIP_DEFLATED, compresslevel=9)
    with ZipFile(temp) as out:
        check(out.testzip() is None and out.namelist() == names + sorted(added), 'Invalid result')
        check({n for n in names if out.read(n) != base.read(n)} == changed, 'Unexpected entry differences')
    temp.replace(output)
print(hashlib.sha256(output.read_bytes()).hexdigest(), output)
