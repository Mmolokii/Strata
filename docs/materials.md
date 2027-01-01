# Materials

What Strata's world is made of: real rocks, sediments and minerals, defined in [`Materials.java`](../core/src/main/java/io/github/mmolokii/strata/core/material/Materials.java). A test fails if this page and the code disagree.

**Ids are permanent.** Saved worlds store them, so new materials go at the end, and none is ever reused, reordered or removed. A material's colour or properties may change.

## What the numbers mean

- **Hardness** is on the Mohs scale, to the nearest half. Mohs is defined for minerals, so a rock's value is a judgement based on its main minerals. An ore has the hardness of its ore mineral. Loose materials and fluids are 0, because they come apart without being scratched.
- **Density** is in kg/m³, for a whole block with its pores full of water, as rock is underground.
- **Porosity** is the share of the block that is pore space, in percent.
- **Colour** is the plain display colour, chosen by eye to look like the material and to stand out from its neighbours.

These are typical values for a game, not measurements of a particular rock. Real rocks vary widely.

## Where they come from

| Mark | Source |
|---|---|
| [S] | P. V. Sharma (1997), Table 2.1, wet densities, as shown by [UBC's geophysics notes](https://www.eoas.ubc.ca/courses/eosc350/content/foundations/properties/density.htm) |
| [G] | Woessner and Poeter (2020), Table 1, total porosity, [The Groundwater Project](https://books.gw-project.org/hydrogeologic-properties-of-earth-materials-and-principles-of-groundwater-flow/chapter/total-porosity/) |
| [T] | Engineering ToolBox, [Dirt and Mud: Densities](https://www.engineeringtoolbox.com/dirt-mud-densities-d_1727.html) |
| [W] | Wikipedia's article on the material: [magma](https://en.wikipedia.org/wiki/Magma), [bulk density](https://en.wikipedia.org/wiki/Bulk_density), [chalk](https://en.wikipedia.org/wiki/Chalk), [anthracite](https://en.wikipedia.org/wiki/Anthracite), [bituminous coal](https://en.wikipedia.org/wiki/Bituminous_coal), [basalt](https://en.wikipedia.org/wiki/Basalt), [obsidian](https://en.wikipedia.org/wiki/Obsidian), [slate](https://en.wikipedia.org/wiki/Slate) |
| minerals | Mineral hardness and density from [webmineral.com](https://webmineral.com/), except quartz density (2650, from the Groundwater Project), and hornblende and serpentine (Wikipedia) |
| mix | Calculated: density = porosity × 1000 + (1 − porosity) × mineral density, rounded to 10 |
| ore mix | The same, assuming a rich ore: 30% ore mineral and 70% quartz by volume |
| estimate | A judgement with no source found. Replace it if you find one |

## The materials

| Id | Key | Category | Hardness | Density | Porosity | Colour | Hardness from | Density from | Porosity from |
|---|---|---|---|---|---|---|---|---|---|
| 0 | `strata:air` | fluid | 0.0 | 1 | 0 | `#BFD9EA` | — | rounded from about 1.2 | — |
| 1 | `strata:water` | fluid | 0.0 | 1000 | 0 | `#2F6690` | — | definition | — |
| 2 | `strata:lava` | fluid | 0.0 | 2700 | 0 | `#E4572E` | — | [W] basaltic magma 2650–2800 | — |
| 3 | `strata:gravel` | loose | 0.0 | 2000 | 30 | `#8C8579` | loose | [T] wet 2000 | [G] 25–35 |
| 4 | `strata:sand` | loose | 0.0 | 1905 | 38 | `#DCC48E` | loose | [T] wet 1905; [S] 1600–2000 | [G] 26–50 |
| 5 | `strata:silt` | loose | 0.0 | 1960 | 42 | `#B39B78` | loose | mix: quartz | [G] 35–50 |
| 6 | `strata:clay` | loose | 0.0 | 1760 | 50 | `#A9705A` | loose | [T] wet 1760 | [G] 45–55 |
| 7 | `strata:loam` | loose | 0.0 | 1810 | 51 | `#5B4330` | loose | mix: dry 1300 ([W] mineral soil 1000–1600) plus water | from the same dry density and quartz grains |
| 8 | `strata:peat` | loose | 0.0 | 1080 | 80 | `#33271F` | loose | estimate | estimate |
| 9 | `strata:conglomerate` | sedimentary | 6.0 | 2400 | 15 | `#9C7B62` | estimate: quartz pebbles, weaker cement | mix: quartz | estimate, within [G] sandstone |
| 10 | `strata:sandstone` | sedimentary | 6.0 | 2350 | 18 | `#C98F55` | estimate: quartz grains, weaker cement | [S] 2150–2650 | [G] 5–30 |
| 11 | `strata:siltstone` | sedimentary | 5.0 | 2240 | 25 | `#96806A` | estimate | mix: quartz | [G] 20–40 |
| 12 | `strata:shale` | sedimentary | 3.0 | 2400 | 8 | `#565B63` | estimate: clay and mica | [S] younger shale, average 2400 | [G] 1–10 |
| 13 | `strata:limestone` | sedimentary | 3.0 | 2600 | 6 | `#CFC7AE` | calcite 3 | [S] 2500–2750 | [G] 1–25 |
| 14 | `strata:dolostone` | sedimentary | 3.5 | 2750 | 5 | `#BFA98F` | dolomite 3.5–4 | mix: dolomite 2840 | [G] 1–25 |
| 15 | `strata:chalk` | sedimentary | 2.0 | 2030 | 40 | `#F0EEE2` | estimate: calcite 3, but weakly bound | mix: calcite 2710 | [W] 35–47 |
| 16 | `strata:chert` | sedimentary | 7.0 | 2620 | 2 | `#7A4B3A` | quartz 7 | mix: quartz | estimate |
| 17 | `strata:rock_salt` | sedimentary | 2.5 | 2200 | 1 | `#E8CFC9` | halite 2.5 | [S] average 2200 | estimate |
| 18 | `strata:gypsum` | sedimentary | 2.0 | 2300 | 1 | `#E2DDD0` | gypsum 2 | [S] 2300 | estimate |
| 19 | `strata:coal` | sedimentary | 2.5 | 1350 | 5 | `#1E1E22` | estimate: below anthracite, [W] 2.75–3 | [W] bituminous 1346 | estimate |
| 20 | `strata:granite` | igneous | 6.5 | 2670 | 1 | `#C79A8B` | feldspar 6, quartz 7 | [S] average 2670 | [G] 0.01–3 |
| 21 | `strata:diorite` | igneous | 6.0 | 2810 | 1 | `#8F9394` | plagioclase 6–6.5, hornblende 5–6 | [S] quartz diorite, average 2810 | as granite |
| 22 | `strata:gabbro` | igneous | 6.0 | 2980 | 1 | `#4A5150` | plagioclase 6–6.5, augite 5–6.5 | [S] average 2980 | as granite |
| 23 | `strata:peridotite` | igneous | 6.5 | 3230 | 1 | `#6B7A45` | olivine 6.5–7 | [S] average 3230 | as granite |
| 24 | `strata:basalt` | igneous | 6.0 | 2900 | 5 | `#35383D` | plagioclase 6–6.5, augite 5–6.5 | [W] average 2900; [S] 2700–3300 | [G] 5–30 when fractured |
| 25 | `strata:andesite` | igneous | 6.0 | 2700 | 5 | `#77706F` | plagioclase 6–6.5 | estimate: between rhyolite and basalt | estimate, as basalt |
| 26 | `strata:rhyolite` | igneous | 6.5 | 2520 | 5 | `#D3A59A` | feldspar 6, quartz 7 | mix: quartz and feldspar, 2600 | estimate, as basalt |
| 27 | `strata:obsidian` | igneous | 5.5 | 2400 | 0 | `#14101A` | [W] 5–6 | [W] about 2400 | estimate: solid glass |
| 28 | `strata:tuff` | igneous | 3.0 | 1980 | 30 | `#B8AD94` | estimate: weakly bound ash | mix: volcanic glass 2400 | [G] 10–55 |
| 29 | `strata:slate` | metamorphic | 3.0 | 2750 | 1 | `#46546B` | mica 2–3, with quartz | [W] 2700–2800 | estimate |
| 30 | `strata:schist` | metamorphic | 4.0 | 2720 | 2 | `#7D8573` | estimate: mica 2–3 and quartz 7 | mix: quartz and mica, 2750 | estimate |
| 31 | `strata:gneiss` | metamorphic | 6.5 | 2700 | 1 | `#A79C96` | feldspar 6, quartz 7 | [S] average 2700 | [G] 0.01–3 |
| 32 | `strata:marble` | metamorphic | 3.0 | 2690 | 1 | `#EDE6E3` | calcite 3 | mix: calcite 2710 | estimate |
| 33 | `strata:quartzite` | metamorphic | 7.0 | 2650 | 1 | `#D9B8A6` | quartz 7 | [S] 2600–2700 | estimate |
| 34 | `strata:serpentinite` | metamorphic | 3.5 | 2600 | 2 | `#4F7355` | lizardite 2.5, antigorite 3.5–4 | [S] average 2600 | estimate |
| 35 | `strata:vein_quartz` | ore | 7.0 | 2630 | 1 | `#F4F1EC` | quartz 7 | mix: quartz | estimate |
| 36 | `strata:banded_iron` | ore | 6.5 | 3420 | 1 | `#7E2F27` | hematite 6.5, quartz 7 | ore mix: hematite 5300, with porosity | estimate |
| 37 | `strata:magnetite_ore` | ore | 6.0 | 3380 | 1 | `#2B2B33` | magnetite 5.5–6 | ore mix: magnetite 5150 | estimate |
| 38 | `strata:chalcopyrite_ore` | ore | 3.5 | 3090 | 1 | `#B8963E` | chalcopyrite 3.5 | ore mix: chalcopyrite 4190 | estimate |
| 39 | `strata:galena_ore` | ore | 2.5 | 4040 | 1 | `#6E7787` | galena 2.5 | ore mix: galena 7400 | estimate |
| 40 | `strata:sphalerite_ore` | ore | 4.0 | 3050 | 1 | `#8A5A2B` | sphalerite 3.5–4 | ore mix: sphalerite 4050 | estimate |
| 41 | `strata:cassiterite_ore` | ore | 6.5 | 3900 | 1 | `#4B3621` | cassiterite 6–7 | ore mix: cassiterite 6900 | estimate |
| 42 | `strata:native_copper_ore` | ore | 3.0 | 4500 | 1 | `#B8602F` | copper 2.5–3 | ore mix: copper 8940 | estimate |
| 43 | `strata:gold_quartz` | ore | 3.0 | 2630 | 1 | `#E6CF7A` | gold 2.5–3 | as vein quartz: gold is a trace | estimate |
| 44 | `strata:placer_gold` | ore | 0.0 | 2000 | 30 | `#A8935A` | loose | as gravel: gold is a trace | as gravel |
