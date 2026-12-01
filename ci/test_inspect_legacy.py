"""Hosted checks for the read-only audit's privacy and refusal behavior."""
import json
import math
import struct
import unittest

from inspect_legacy import NbtReader, audit_config, audit_entities


class LegacyAuditTests(unittest.TestCase):
    def test_entity_report_excludes_player_identity_location_and_item_components(self):
        source = [{"id": "minecraft:player", "CustomName": "private-person", "UUID": [1, 2, 3, 4]},
                  {"id": "minecraft:zombie", "UUID": [5, 6, 7, 8], "Pos": [101, 44, 908],
                   "CustomName": "private-mob-name", "HandItems": [{"components": {"custom_name": "private-item"}}],
                   "Health": 20, "NeoForgeData": {"InfernalMobsMod": "Bulwark UnknownTrait ", "infernalMaxHealth": 40}}]
        output = json.dumps(audit_entities(source))
        for value in ("private-person", "private-mob-name", "private-item", "UUID", "Pos", "908"):
            self.assertNotIn(value, output)
        self.assertEqual(audit_entities(source)["counts"]["unknown_trait_mobs"], 1)
        self.assertFalse(audit_entities(source)["migration_performed"])

    def test_normal_and_unmarked_existing_entities_are_never_migration_targets(self):
        output = audit_entities([{"id": "minecraft:iron_golem", "NeoForgeData": {"InfernalMobsMod": "notInfernal"}},
                                 {"id": "minecraft:iron_golem"}])
        self.assertEqual(output["counts"]["already_normal_do_not_roll"], 1)
        self.assertEqual(output["counts"]["unmarked_existing_do_not_roll"], 1)

    def test_missing_disabled_traits_and_ambiguous_mappings_do_not_get_enabled(self):
        output = audit_config({"modsEnabled": {"MM_Lifesteal": True, "MM_Bulwark": False, "MM_Custom": True},
                               "permittedentities": {"Zombie": True}}, {"Zombie": ["minecraft:zombie", "example:zombie"]})
        self.assertEqual(output["enabled_legacy_traits"], ["LifeSteal"])
        self.assertEqual(output["disabled_legacy_traits"], ["Bulwark"])
        self.assertIn("Regen", output["absent_legacy_traits_not_enabled"])
        self.assertEqual(output["unresolved_entity_keys"], ["Zombie"])
        self.assertEqual(output["unknown_traits"], ["MM_Custom"])

    def test_loot_reports_hashes_without_private_components(self):
        item = '{id:"minecraft:stone",count:1,components:{"minecraft:custom_name":"private-item-name"}}'
        output = audit_config({"droppedItemIDsElite": [item]})
        self.assertEqual(output["loot_summaries"]["droppedItemIDsElite"]["entries"], 1)
        self.assertNotIn("private-item-name", json.dumps(output))
        self.assertEqual(len(output["loot_summaries"]["droppedItemIDsElite"]["sha256"]), 64)

    def test_invalid_denominators_and_nonfinite_health_are_reported(self):
        output = audit_config({"eliteRarity": True, "ultraRarity": 0, "infernoRarity": 7,
                               "entitybasehealth": {"Zombie": math.inf}})
        self.assertEqual(output["nested_rarity_denominators"], {"infernoRarity": 7})
        self.assertEqual(len([i for i in output["issues"] if "Rarity" in i]), 2)
        self.assertTrue(any("entitybasehealth" in i for i in output["issues"]))

    def test_truncated_and_oversize_nbt_are_rejected(self):
        with self.assertRaises(ValueError):
            NbtReader(b"\x0a\x00\x00\x08\x00\x02id\x00\x20short").root()
        oversized_list = b"\x0a\x00\x00\x09\x00\x01a\x03" + struct.pack(">i", 1_000_000)
        with self.assertRaises(ValueError):
            NbtReader(oversized_list).root()

    def test_plain_nbt_entity_export(self):
        nbt = b"\x0a\x00\x00\x08\x00\x02id\x00\x10minecraft:zombie\x00"
        self.assertEqual(NbtReader(nbt).root(), {"id": "minecraft:zombie"})


if __name__ == "__main__":
    unittest.main()
