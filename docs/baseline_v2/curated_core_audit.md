# Curated Core Exercise Pool — Audit Report (Baseline v2.0.1)

- **Total dataset exercises enriched:** 1324 (`taxonomy_verified = false` by default)
- **Curated Core Pool (`taxonomy_verified = true`):** 164 exercises
- **Sources:** `SRC-ACSM-2026`, `SRC-HELMS-PYRAMID`, `curated_core_v2.0.1`

## Distribution by Primary Muscle Group

| Muscle Group | Curated Count |
| :--- | :---: |
| `back` | 22 |
| `biceps` | 15 |
| `calves` | 10 |
| `chest` | 18 |
| `core` | 18 |
| `glutes` | 14 |
| `hamstrings` | 14 |
| `quads` | 18 |
| `shoulders` | 20 |
| `triceps` | 15 |

## Distribution by Equipment Slug

| Equipment | Curated Count |
| :--- | :---: |
| `barbell` | 47 |
| `dumbbell` | 39 |
| `cable` | 30 |
| `leverage_machine` | 27 |
| `body_weight` | 21 |

## Full Curated Core List (Ready for Quick Audit)

| ID | Canonical Name | Equipment | Pattern | Primary | Secondary | Sub-Muscles | Injury Exclusions |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `0007` | alternate lateral pulldown | `cable` | `compound` | `back` | `biceps` | `lats_vertical_pull` | — |
| `0017` | assisted pull-up | `leverage_machine` | `compound` | `back` | `biceps, forearms` | `lats_vertical_pull` | — |
| `0027` | Barbell Bent Over Row | `barbell` | `compound` | `back` | `biceps, rear_delts` | `upper_back_row` | `lower_back_pain` |
| `0049` | barbell incline row | `barbell` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | — |
| `0064` | barbell one arm bent over row | `barbell` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | `lower_back_pain` |
| `0073` | barbell pullover | `barbell` | `isolation` | `back` | `chest, triceps` | `lats_isolation` | — |
| `0150` | cable bar lateral pulldown | `cable` | `compound` | `back` | `biceps` | `lats_vertical_pull` | — |
| `0180` | cable low seated row | `cable` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | — |
| `0189` | cable one arm bent over row | `cable` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | `lower_back_pain` |
| `0198` | cable pulldown | `cable` | `compound` | `back` | `biceps, forearms` | `lats_vertical_pull` | — |
| `0248` | cambered bar lying row | `barbell` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | — |
| `0292` | dumbbell one arm bent-over row | `dumbbell` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | — |
| `0293` | dumbbell bent over row | `dumbbell` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | `lower_back_pain` |
| `0327` | dumbbell incline row | `dumbbell` | `compound` | `back` | `biceps, rear_delts` | `upper_back_row` | — |
| `0498` | inverted row with straps | `body_weight` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | — |
| `0499` | inverted row | `body_weight` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | — |
| `0572` | lever assisted chin-up | `leverage_machine` | `compound` | `back` | `biceps, forearms` | `lats_vertical_pull` | — |
| `0579` | lever front pulldown | `leverage_machine` | `compound` | `back` | `biceps` | `lats_vertical_pull` | — |
| `0581` | lever high row | `leverage_machine` | `compound` | `back` | `biceps` | `upper_back_row` | — |
| `0588` | lever narrow grip seated row | `leverage_machine` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | — |
| `1328` | dumbbell lying rear delt row | `dumbbell` | `compound` | `back` | `rear_delts, biceps` | `upper_back_row` | — |
| `1329` | dumbbell palm rotational bent over row | `dumbbell` | `compound` | `back` | `biceps, forearms` | `upper_back_row` | `lower_back_pain` |
| `0023` | barbell alternate biceps curl | `barbell` | `isolation` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0031` | barbell curl | `barbell` | `isolation` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0038` | barbell drag curl | `barbell` | `isolation` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0059` | barbell lying preacher curl | `barbell` | `isolation` | `biceps` | `forearms` | `biceps_short_head` | `elbow_tendinitis` |
| `0072` | barbell prone incline curl | `barbell` | `isolation` | `biceps` | `forearms` | `biceps_long_head` | `elbow_tendinitis` |
| `0139` | biceps narrow pull-ups | `body_weight` | `compound` | `biceps` | `forearms, rear_delts` | `biceps_isolation` | — |
| `0140` | biceps pull-up | `body_weight` | `compound` | `biceps` | `forearms, rear_delts` | `biceps_isolation` | — |
| `0182` | cable lying close-grip curl | `cable` | `isolation` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0285` | dumbbell alternate biceps curl | `dumbbell` | `isolation` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0294` | Dumbbell Biceps Curl | `dumbbell` | `isolation` | `biceps` | — | `biceps_isolation` | `elbow_tendinitis` |
| `0297` | dumbbell concentration curl | `dumbbell` | `isolation` | `biceps` | `forearms` | `biceps_short_head` | `elbow_tendinitis` |
| `0313` | dumbbell hammer curl | `dumbbell` | `isolation` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0575` | lever bicep curl | `leverage_machine` | `isolation` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0592` | lever preacher curl | `leverage_machine` | `isolation` | `biceps` | `forearms` | `biceps_short_head` | `elbow_tendinitis` |
| `1638` | cable pulldown bicep curl | `cable` | `compound` | `biceps` | `forearms` | `biceps_isolation` | `elbow_tendinitis` |
| `0088` | barbell seated calf raise | `barbell` | `isolation` | `calves` | `hamstrings, quads` | `soleus` | — |
| `0284` | donkey calf raise | `body_weight` | `isolation` | `calves` | `hamstrings, glutes` | `gastrocnemius` | — |
| `0409` | dumbbell single leg calf raise | `dumbbell` | `isolation` | `calves` | — | `gastrocnemius` | — |
| `0417` | dumbbell standing calf raise | `dumbbell` | `isolation` | `calves` | — | `gastrocnemius` | — |
| `0594` | lever seated calf raise | `leverage_machine` | `isolation` | `calves` | — | `soleus` | — |
| `0605` | lever standing calf raise | `leverage_machine` | `isolation` | `calves` | — | `gastrocnemius` | — |
| `1370` | barbell floor calf raise | `barbell` | `isolation` | `calves` | `hamstrings` | `gastrocnemius` | — |
| `1373` | bodyweight standing calf raise | `body_weight` | `isolation` | `calves` | — | `gastrocnemius` | — |
| `1375` | cable standing calf raise | `cable` | `isolation` | `calves` | `hamstrings, glutes` | `gastrocnemius` | — |
| `1376` | cable standing one leg calf raise | `cable` | `isolation` | `calves` | — | `gastrocnemius` | — |
| `0025` | Barbell Bench Press | `barbell` | `compound` | `chest` | `front_delts, triceps` | `mid_chest` | `shoulder_impingement, acute_pec_strain` |
| `0033` | barbell decline bench press | `barbell` | `compound` | `chest` | `triceps, front_delts` | `lower_chest` | `shoulder_impingement, acute_pec_strain` |
| `0047` | barbell incline bench press | `barbell` | `compound` | `chest` | `front_delts, triceps` | `upper_chest` | `shoulder_impingement, acute_pec_strain` |
| `0122` | barbell wide bench press | `barbell` | `compound` | `chest` | `front_delts, triceps` | `mid_chest` | `shoulder_impingement, acute_pec_strain` |
| `0151` | cable bench press | `cable` | `compound` | `chest` | `triceps, front_delts` | `mid_chest` | `shoulder_impingement, acute_pec_strain` |
| `0169` | cable incline bench press | `cable` | `compound` | `chest` | `front_delts, triceps` | `upper_chest` | `shoulder_impingement, acute_pec_strain` |
| `0251` | chest dip | `body_weight` | `compound` | `chest` | `triceps, front_delts` | `lower_chest` | `shoulder_impingement, acute_pec_strain, elbow_tendinitis` |
| `0279` | decline push-up | `body_weight` | `compound` | `chest` | `triceps, front_delts` | `lower_chest` | `wrist_pain` |
| `0289` | dumbbell bench press | `dumbbell` | `compound` | `chest` | `triceps, front_delts` | `mid_chest` | `shoulder_impingement, acute_pec_strain` |
| `0301` | dumbbell decline bench press | `dumbbell` | `compound` | `chest` | `triceps, front_delts` | `lower_chest` | `shoulder_impingement, acute_pec_strain` |
| `0314` | Incline Dumbbell Press | `dumbbell` | `compound` | `chest` | `front_delts, triceps` | `upper_chest` | `shoulder_impingement` |
| `0577` | lever chest press | `leverage_machine` | `compound` | `chest` | `triceps, front_delts` | `mid_chest` | — |
| `1256` | barbell reverse grip decline bench press | `barbell` | `compound` | `chest` | `triceps, front_delts` | `lower_chest` | `shoulder_impingement, acute_pec_strain` |
| `1261` | cable decline press | `cable` | `compound` | `chest` | `triceps, front_delts` | `lower_chest` | — |
| `1265` | cable one arm incline press | `cable` | `compound` | `chest` | `front_delts, triceps` | `upper_chest` | — |
| `1274` | deep push up | `dumbbell` | `compound` | `chest` | `triceps, front_delts` | `mid_chest` | `wrist_pain` |
| `1299` | lever incline chest press | `leverage_machine` | `compound` | `chest` | `front_delts, triceps` | `upper_chest` | — |
| `1624` | dumbbell reverse bench press | `dumbbell` | `compound` | `chest` | `triceps, front_delts` | `mid_chest` | `shoulder_impingement, acute_pec_strain` |
| `0001` | 3/4 sit-up | `body_weight` | `isolation` | `core` | `erectors` | `anterior_core_flexion` | — |
| `0002` | 45° side bend | `body_weight` | `isolation` | `core` | `obliques` | `obliques_rotation` | — |
| `0071` | barbell press sit-up | `barbell` | `isolation` | `core` | `front_delts, chest` | `anterior_core_flexion` | — |
| `0084` | barbell rollerout | `barbell` | `isolation` | `core` | `erectors` | `anterior_core_flexion` | — |
| `0094` | barbell seated twist | `barbell` | `isolation` | `core` | `obliques, erectors` | `obliques_rotation` | — |
| `0103` | barbell standing ab rollerout | `barbell` | `isolation` | `core` | `shoulders, erectors` | `anterior_core_flexion` | — |
| `0112` | barbell standing twist | `barbell` | `isolation` | `core` | `obliques, erectors` | `obliques_rotation` | — |
| `0174` | cable judo flip | `cable` | `isolation` | `core` | `obliques, shoulders` | `anterior_core_flexion` | — |
| `0175` | cable kneeling crunch | `cable` | `isolation` | `core` | `obliques` | `anterior_core_flexion` | — |
| `0212` | cable seated crunch | `cable` | `isolation` | `core` | `obliques` | `anterior_core_flexion` | — |
| `0222` | cable side bend | `cable` | `isolation` | `core` | `obliques` | `obliques_rotation` | — |
| `0223` | cable side crunch | `cable` | `isolation` | `core` | `obliques` | `obliques_rotation` | — |
| `0407` | dumbbell side bend | `dumbbell` | `isolation` | `core` | `obliques` | `obliques_rotation` | — |
| `0464` | front plank with twist | `body_weight` | `isolation` | `core` | `obliques, shoulders` | `anti_extension_core` | — |
| `0583` | lever kneeling twist | `leverage_machine` | `isolation` | `core` | `obliques, erectors` | `obliques_rotation` | — |
| `0600` | lever seated leg raise crunch | `leverage_machine` | `isolation` | `core` | — | `anterior_core_flexion` | — |
| `0777` | spell caster | `dumbbell` | `isolation` | `core` | `obliques, erectors` | `anterior_core_flexion` | — |
| `1452` | lever seated crunch | `leverage_machine` | `isolation` | `core` | `obliques` | `anterior_core_flexion` | — |
| `0032` | barbell deadlift | `barbell` | `compound` | `glutes` | `hamstrings, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `0066` | barbell one arm side deadlift | `barbell` | `compound` | `glutes` | `hamstrings, quads, erectors` | `hip_abduction_glute` | `lower_back_pain` |
| `0117` | barbell sumo deadlift | `barbell` | `compound` | `glutes` | `hamstrings, quads, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `0157` | cable deadlift | `cable` | `compound` | `glutes` | `hamstrings, quads, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `0228` | cable standing hip extension | `cable` | `isolation` | `glutes` | `hamstrings, quads` | `hip_extension_glute` | — |
| `0295` | dumbbell clean | `dumbbell` | `compound` | `glutes` | `hamstrings, quads, calves` | `hip_extension_glute` | — |
| `0300` | dumbbell deadlift | `dumbbell` | `compound` | `glutes` | `hamstrings, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `0578` | lever deadlift | `leverage_machine` | `compound` | `glutes` | `hamstrings, quads, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `0593` | lever reverse hyperextension | `leverage_machine` | `isolation` | `glutes` | `hamstrings, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `1409` | barbell glute bridge | `barbell` | `compound` | `glutes` | `hamstrings, erectors` | `hip_extension_glute` | — |
| `1756` | barbell single leg deadlift | `barbell` | `compound` | `glutes` | `hamstrings, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `1757` | dumbbell single leg deadlift | `dumbbell` | `compound` | `glutes` | `hamstrings, erectors` | `hip_extension_glute` | `lower_back_pain` |
| `3013` | low glute bridge on floor | `body_weight` | `compound` | `glutes` | `hamstrings, core` | `hip_extension_glute` | — |
| `3561` | glute bridge march | `body_weight` | `compound` | `glutes` | `hamstrings, quads` | `hip_extension_glute` | — |
| `0044` | barbell good morning | `barbell` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0085` | barbell romanian deadlift | `barbell` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0090` | barbell seated good morning | `barbell` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0115` | barbell stiff leg good morning | `barbell` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0116` | barbell straight leg deadlift | `barbell` | `compound` | `hamstrings` | `glutes, erectors` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0339` | dumbbell lying femoral | `dumbbell` | `isolation` | `hamstrings` | `glutes` | `hip_hinge_hamstring` | — |
| `0432` | dumbbell stiff leg deadlift | `dumbbell` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0434` | dumbbell straight leg deadlift | `dumbbell` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0555` | kick out sit | `body_weight` | `isolation` | `hamstrings` | `quads, glutes` | `hip_hinge_hamstring` | — |
| `0582` | lever kneeling leg curl | `leverage_machine` | `isolation` | `hamstrings` | `glutes` | `knee_flexion_hamstring` | `elbow_tendinitis` |
| `1459` | dumbbell romanian deadlift | `dumbbell` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `3193` | glute-ham raise | `body_weight` | `compound` | `hamstrings` | `glutes, erectors` | `hip_hinge_hamstring` | — |
| `3235` | cable assisted inverse leg curl | `cable` | `isolation` | `hamstrings` | `glutes, calves` | `knee_flexion_hamstring` | `elbow_tendinitis` |
| `3759` | lever seated good morning | `leverage_machine` | `compound` | `hamstrings` | `erectors, glutes` | `hip_hinge_hamstring` | `lower_back_pain` |
| `0024` | barbell bench front squat | `barbell` | `compound` | `quads` | `hamstrings, glutes, calves` | `knee_extension_compound` | `knee_pain, lower_back_pain, wrist_pain` |
| `0026` | barbell bench squat | `barbell` | `compound` | `quads` | `glutes, hamstrings, calves` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `0029` | barbell clean-grip front squat | `barbell` | `compound` | `quads` | `hamstrings, calves, core, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain, wrist_pain` |
| `0039` | barbell front chest squat | `barbell` | `compound` | `quads` | `hamstrings, calves, core, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `0043` | Barbell Back Squat | `barbell` | `compound` | `quads` | `glutes, erectors` | `knee_extension_compound` | `lower_back_pain, knee_pain` |
| `0291` | dumbbell bench squat | `dumbbell` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `0336` | dumbbell lunge | `dumbbell` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain` |
| `0371` | dumbbell plyo squat | `dumbbell` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `0381` | dumbbell rear lunge | `dumbbell` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain` |
| `0411` | dumbbell single leg squat | `dumbbell` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `0514` | jump squat | `body_weight` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `0585` | Leg Extension | `leverage_machine` | `isolation` | `quads` | — | `knee_extension_isolation` | `knee_pain` |
| `0809` | suspended split squat | `body_weight` | `compound` | `quads` | `glutes, hamstrings, calves` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `1460` | walking lunge | `body_weight` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain` |
| `1644` | cable squatting curl | `cable` | `compound` | `quads` | `forearms, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain, elbow_tendinitis` |
| `1717` | cable squat row (with rope attachment) | `cable` | `compound` | `quads` | `biceps, back, glutes` | `knee_extension_compound` | `knee_pain, lower_back_pain` |
| `2287` | lever alternate leg press | `leverage_machine` | `compound` | `quads` | `hamstrings, glutes` | `knee_extension_compound` | `knee_pain` |
| `2611` | lever horizontal one leg press | `leverage_machine` | `compound` | `quads` | `hamstrings, calves, glutes` | `knee_extension_compound` | `knee_pain` |
| `0076` | barbell rear delt row | `barbell` | `compound` | `shoulders` | `traps, back, biceps` | `rear_delt` | — |
| `0091` | barbell seated overhead press | `barbell` | `compound` | `shoulders` | `triceps, back` | `front_delt` | `shoulder_impingement` |
| `0120` | barbell upright row | `barbell` | `compound` | `shoulders` | `traps, biceps` | `side_delt` | `shoulder_impingement` |
| `0123` | barbell wide-grip upright row | `barbell` | `compound` | `shoulders` | `traps, biceps` | `side_delt` | `shoulder_impingement` |
| `0148` | cable alternate shoulder press | `cable` | `compound` | `shoulders` | `triceps, back` | `front_delt` | `shoulder_impingement` |
| `0154` | cable cross-over revers fly | `cable` | `isolation` | `shoulders` | `back, traps` | `front_delt` | `shoulder_impingement` |
| `0202` | cable rear delt row (stirrups) | `cable` | `compound` | `shoulders` | `traps, back, biceps` | `rear_delt` | — |
| `0219` | cable shoulder press | `cable` | `compound` | `shoulders` | `triceps, back` | `front_delt` | `shoulder_impingement` |
| `0246` | cable upright row | `cable` | `compound` | `shoulders` | `traps, biceps` | `side_delt` | `shoulder_impingement` |
| `0334` | Dumbbell Lateral Raise | `dumbbell` | `isolation` | `shoulders` | — | `side_delt` | `shoulder_impingement` |
| `0363` | dumbbell one arm upright row | `dumbbell` | `compound` | `shoulders` | `traps, biceps` | `side_delt` | `shoulder_impingement` |
| `0405` | dumbbell seated shoulder press | `dumbbell` | `compound` | `shoulders` | `triceps, back` | `front_delt` | `shoulder_impingement` |
| `0437` | dumbbell upright row | `dumbbell` | `compound` | `shoulders` | `traps, biceps` | `side_delt` | `shoulder_impingement` |
| `0584` | lever lateral raise | `leverage_machine` | `isolation` | `shoulders` | `traps, back` | `side_delt` | `shoulder_impingement` |
| `0587` | lever military press | `leverage_machine` | `compound` | `shoulders` | `triceps` | `front_delt` | `shoulder_impingement` |
| `0590` | lever one arm shoulder press | `leverage_machine` | `compound` | `shoulders` | `triceps, back` | `front_delt` | `shoulder_impingement` |
| `0603` | lever shoulder press | `leverage_machine` | `compound` | `shoulders` | `triceps, chest` | `front_delt` | `shoulder_impingement` |
| `1700` | dumbbell push press | `dumbbell` | `compound` | `shoulders` | `triceps, core` | `front_delt` | — |
| `2271` | left hook. boxing | `body_weight` | `isolation` | `shoulders` | `biceps, triceps, forearms` | `front_delt` | — |
| `3305` | barbell thruster | `barbell` | `compound` | `shoulders` | `quads, glutes, hamstrings, core` | `front_delt` | — |
| `0030` | barbell close-grip bench press | `barbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement` |
| `0052` | barbell jm bench press | `barbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement` |
| `0055` | barbell lying close-grip press | `barbell` | `isolation` | `triceps` | `chest, front_delts` | `triceps_long_head` | — |
| `0065` | barbell one arm floor press | `barbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | — |
| `0200` | Cable Triceps Pushdown | `cable` | `isolation` | `triceps` | — | `triceps_lateral_head` | `elbow_tendinitis` |
| `0201` | cable pushdown | `cable` | `isolation` | `triceps` | `forearms` | `triceps_lateral_head` | `elbow_tendinitis` |
| `0259` | close-grip push-up | `body_weight` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `wrist_pain` |
| `0283` | diamond push-up | `body_weight` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `wrist_pain` |
| `0352` | dumbbell neutral grip bench press | `dumbbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement` |
| `0591` | lever overhand triceps dip | `leverage_machine` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement, elbow_tendinitis` |
| `0660` | push-up close-grip off dumbbell | `dumbbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `wrist_pain` |
| `1451` | lever seated dip | `leverage_machine` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement, elbow_tendinitis` |
| `1623` | dumbbell palms in incline bench press | `dumbbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement` |
| `1719` | barbell incline close grip bench press | `barbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement` |
| `1743` | dumbbell twisting bench press | `dumbbell` | `compound` | `triceps` | `chest, front_delts` | `triceps_compound` | `shoulder_impingement` |
