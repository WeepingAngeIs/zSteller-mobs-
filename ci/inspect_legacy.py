#!/usr/bin/env python3
"""Read-only legacy audit. Only explicitly supplied copies are opened.

Reports counts, validated rule keys, and hashes, never player names, UUIDs,
coordinates, raw item components, or raw entity NBT. Does not migrate anything.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import re
import struct
import sys
import tomllib
import zlib
from collections import Counter
from pathlib import Path

MAX_BYTES = 32 * 1024 * 1024
MAX_COLLECTION = 100_000
MAX_DEPTH = 64
TRAITS = frozenset("1UP Alchemist Berserk Blastoff Bulwark Choke Cloaking Darkness Ender Exhaust Fiery Ghastly Gravity LifeSteal Ninja Poisonous Quicksand Regen Rust Sapper Sprint Sticky Storm Unyielding Vengeance Weakness Webber Wither".split())
TRAIT_KEYS = {"mm_" + name.lower(): name for name in TRAITS}
SAFE_NAME = re.compile(r"[A-Za-z0-9_:.+/$-]{1,160}\Z")
CONFIG_FIELDS = frozenset("antiMobFarm mobFarmCheckIntervals mobFarmDamageTrigger eliteRarity ultraRarity infernoRarity useSimpleEntityClassNames disableHealthBar modHealthFactor maxDamage droppedItemIDsElite droppedItemIDsUltra droppedItemIDsInfernal dimensionIDBlackList entityTagBlackList modsEnabled permittedentities entitiesalwaysinfernal entitybasehealth".split())


def safe_name(value):
    return value if isinstance(value, str) and SAFE_NAME.fullmatch(value) else "<invalid-name>"


def finite(value):
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)


def file_bytes(path):
    path = Path(path)
    if not path.is_file() or path.stat().st_size > MAX_BYTES:
        raise ValueError("input must be a regular file of at most 32 MiB")
    value = path.read_bytes()
    if len(value) > MAX_BYTES:
        raise ValueError("input grew beyond size limit")
    return value


class NbtReader:
    """Bounded big-endian NBT reader for an explicitly exported entity .dat/.nbt.

    Region/world directories are deliberately unsupported. Array content is
    consumed but not retained because entity UUID/position inventory arrays
    are not needed by this audit.
    """
    def __init__(self, data):
        self.data, self.pos, self.nodes = data, 0, 0

    def take(self, size):
        if size < 0 or self.pos + size > len(self.data):
            raise ValueError("truncated NBT")
        out = self.data[self.pos:self.pos + size]
        self.pos += size
        return out

    def number(self, format_):
        return struct.unpack(">" + format_, self.take(struct.calcsize(">" + format_)))[0]

    def string(self):
        return self.take(self.number("H")).decode("utf-8", errors="strict")

    def length(self):
        n = self.number("i")
        if n < 0 or n > MAX_COLLECTION:
            raise ValueError("NBT collection exceeds audit limit")
        return n

    def payload(self, tag, depth=0):
        self.nodes += 1
        if depth > MAX_DEPTH or self.nodes > MAX_COLLECTION:
            raise ValueError("NBT structure exceeds audit limit")
        if tag in {1, 2, 3, 4, 5, 6}:
            return self.number({1: "b", 2: "h", 3: "i", 4: "q", 5: "f", 6: "d"}[tag])
        if tag == 8:
            return self.string()
        if tag in {7, 11, 12}:
            n = self.length()
            self.take(n * {7: 1, 11: 4, 12: 8}[tag])
            return None
        if tag == 9:
            inner, n = self.number("B"), self.length()
            if inner == 0 and n:
                raise ValueError("nonempty NBT end-tag list")
            return [self.payload(inner, depth + 1) for _ in range(n)]
        if tag == 10:
            result = {}
            while True:
                inner = self.number("B")
                if inner == 0:
                    return result
                name = self.string()
                if name in result:
                    raise ValueError("duplicate NBT compound key")
                result[name] = self.payload(inner, depth + 1)
        raise ValueError("unsupported NBT tag type")

    def root(self):
        if self.number("B") != 10:
            raise ValueError("NBT root must be a compound")
        self.string()
        result = self.payload(10)
        if self.pos != len(self.data):
            raise ValueError("unexpected trailing NBT bytes")
        return result


def load_entities(path):
    raw = file_bytes(path)
    if Path(path).suffix.lower() == ".json":
        obj = json.loads(raw)
    else:
        if raw.startswith(b"\x1f\x8b"):
            decoder = zlib.decompressobj(31)
            raw = decoder.decompress(raw, MAX_BYTES + 1)
            if len(raw) > MAX_BYTES or not decoder.eof or decoder.unused_data:
                raise ValueError("compressed NBT exceeds limit or has trailing data")
        obj = NbtReader(raw).root()
    if isinstance(obj, dict):
        obj = obj.get("Entities", obj.get("entities", [obj]))
    if not isinstance(obj, list) or len(obj) > MAX_COLLECTION:
        raise ValueError("expected an entity or Entities list")
    if not all(isinstance(e, dict) for e in obj):
        raise ValueError("entity list contains a non-object")
    return obj


def audit_config(config, mappings=None):
    if not isinstance(config, dict):
        raise ValueError("legacy config root must be an object")
    mappings = mappings or {}
    issues = []
    odds = {}
    for key in ("eliteRarity", "ultraRarity", "infernoRarity"):
        value = config.get(key)
        if not isinstance(value, int) or isinstance(value, bool) or value < 1:
            issues.append(key + ": invalid or absent positive integer denominator")
        else:
            odds[key] = value
    enabled, disabled, unknown = [], [], []
    mods = config.get("modsEnabled", {})
    if not isinstance(mods, dict):
        issues.append("modsEnabled: not an object")
        mods = {}
    for name, value in mods.items():
        canonical = TRAIT_KEYS.get(str(name).lower())
        if canonical is None:
            unknown.append(safe_name(name))
        elif not isinstance(value, bool):
            issues.append("modsEnabled: non-boolean entry " + safe_name(name))
        else:
            (enabled if value else disabled).append(canonical)
    missing_traits = sorted(TRAITS - set(enabled) - set(disabled))
    entity_keys = set()
    for key in ("permittedentities", "entitiesalwaysinfernal", "entitybasehealth"):
        values = config.get(key, {})
        if not isinstance(values, dict):
            issues.append(key + ": not an object")
            continue
        entity_keys.update(values)
        for name, value in values.items():
            valid = finite(value) and value > 0 if key == "entitybasehealth" else isinstance(value, bool)
            if not valid:
                issues.append(key + ": invalid value for " + safe_name(name))
    unresolved = []
    for name in entity_keys:
        candidates = mappings.get(name)
        if not isinstance(candidates, list) or len(candidates) != 1 or not isinstance(candidates[0], str) or ":" not in candidates[0] or safe_name(candidates[0]) == "<invalid-name>":
            unresolved.append(safe_name(name))
    loot = {}
    for key in ("droppedItemIDsElite", "droppedItemIDsUltra", "droppedItemIDsInfernal"):
        values = config.get(key)
        if not isinstance(values, list) or not all(isinstance(v, str) for v in values):
            issues.append(key + ": expected SNBT-string array")
        else:
            loot[key] = {"entries": len(values), "sha256": hashlib.sha256(json.dumps(values, ensure_ascii=False, separators=(",", ":")).encode()).hexdigest(), "registry_validation": "required_in_exact_loaded_pack"}
    return {
        "nested_rarity_denominators": odds,
        "enabled_legacy_traits": sorted(enabled), "disabled_legacy_traits": sorted(disabled),
        "absent_legacy_traits_not_enabled": missing_traits, "unknown_traits": sorted(unknown),
        "entity_setting_keys": len(entity_keys), "unresolved_entity_keys": sorted(unresolved),
        "loot_summaries": loot, "unknown_config_keys": sorted(safe_name(k) for k in config.keys() - CONFIG_FIELDS),
        "issues": issues,
    }


def audit_entities(entities):
    counts, types, traits = Counter(), Counter(), Counter()
    for entity in entities:
        kind = safe_name(entity.get("id"))
        if kind == "minecraft:player":
            counts["players_excluded"] += 1
            continue
        types[kind] += 1
        pdc = entity.get("NeoForgeData", {})
        if not isinstance(pdc, dict):
            counts["malformed_persistent_data"] += 1
            continue
        marker = pdc.get("InfernalMobsMod")
        if marker is None or marker == "":
            counts["unmarked_existing_do_not_roll"] += 1
        elif marker == "notInfernal":
            counts["already_normal_do_not_roll"] += 1
        elif not isinstance(marker, str) or len(marker) > 4096:
            counts["malformed_legacy_marker"] += 1
        else:
            counts["legacy_modified_do_not_auto_migrate"] += 1
            names = marker.split()
            traits.update(safe_name(n) for n in names)
            if len(names) != len(set(names)):
                counts["duplicate_trait_ids"] += 1
            if any(n not in TRAITS for n in names):
                counts["unknown_trait_mobs"] += 1
            maximum = pdc.get("infernalMaxHealth")
            health = entity.get("Health")
            if not finite(maximum) or maximum <= 0 or not finite(health) or health < 0 or health > maximum:
                counts["health_requires_review"] += 1
    return {"counts": dict(sorted(counts.items())), "entity_types": dict(sorted(types.items())), "legacy_trait_counts": dict(sorted(traits.items())), "migration_performed": False}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--config", help="Explicit copied infernalmobs.cfg (JSON)")
    parser.add_argument("--golems", help="Explicit copied infernalirongolems-common.toml")
    parser.add_argument("--entities", action="append", default=[], help="Explicit redacted entity JSON or NBT export; never a world directory")
    parser.add_argument("--entity-map", help="Verified map of legacy name to a list of registry-id candidates; not guessed")
    args = parser.parse_args(argv)
    if not (args.config or args.golems or args.entities):
        parser.error("provide at least one explicit copied input")
    report = {"schema": 1, "read_only": True, "cutover_approved": False, "sources": []}
    try:
        mappings = json.loads(file_bytes(args.entity_map)) if args.entity_map else {}
        if not isinstance(mappings, dict):
            raise ValueError("entity map must be an object")
        for label, path in [("config", args.config), ("golem_config", args.golems)] + [("entity_export", p) for p in args.entities]:
            if path:
                report["sources"].append({"kind": label, "sha256": hashlib.sha256(file_bytes(path)).hexdigest()})
        if args.config:
            report["legacy_config"] = audit_config(json.loads(file_bytes(args.config)), mappings)
        if args.golems:
            data = tomllib.loads(file_bytes(args.golems).decode("utf-8"))
            blacklist = data.get("golemModifierBlacklist", [])
            if not isinstance(blacklist, list):
                raise ValueError("golem blacklist must be an array")
            report["golems"] = {
                "enabled": data.get("enabled") if isinstance(data.get("enabled"), bool) else "invalid_or_missing",
                "allow_player_built": data.get("allowPlayerBuiltGolems") if isinstance(data.get("allowPlayerBuiltGolems"), bool) else "invalid_or_missing",
                "modifier_blacklist": [safe_name(x) for x in blacklist],
            }
        if args.entities:
            entities = []
            for path in args.entities:
                entities.extend(load_entities(path))
                if len(entities) > MAX_COLLECTION:
                    raise ValueError("combined entity exports exceed audit limit")
            report["entity_saves"] = audit_entities(entities)
        print(json.dumps(report, indent=2, sort_keys=True, allow_nan=False))
        return 0
    except (OSError, ValueError, TypeError, RecursionError, struct.error, zlib.error) as exc:
        # Do not echo exception strings: parsers may include private paths/content.
        print(json.dumps({"read_only": True, "cutover_approved": False, "error": "input rejected; verify format, size, structure, and permissions", "error_type": type(exc).__name__}))
        return 2


if __name__ == "__main__":
    sys.exit(main())
