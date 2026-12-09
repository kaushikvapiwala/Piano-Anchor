package pianoanchor.engine.content

import pianoanchor.core.model.CurriculumUnit
import pianoanchor.core.model.KeyMode
import pianoanchor.core.model.KeySignature
import pianoanchor.core.model.TimeSignature

private const val PHRASE_TEMPO_BPM = 66
private const val STACCATO_TEMPO_BPM = 72
private const val MINUET_TEMPO_BPM = 84
private const val FUR_ELISE_TEMPO_BPM = 60

private val THREE_EIGHT = TimeSignature(beats = 3, beatUnit = 8)

/** A minor: no sharps or flats in the signature. */
private val A_MINOR_KEY = KeySignature(0, KeyMode.MINOR)

/**
 * Unit 16, "Classical pieces": phrasing with slurs, staccato, Minuet in G and the opening of Für Elise. The minuet and
 * Für Elise are public domain, with a left hand and marks (slurs, staccato) that are our own arrangement.
 */
internal val UNIT_16: CurriculumUnit =
    CurriculumUnit(
        id = "unit-16",
        title = "Classical pieces",
        skills = listOf(Skills.PHRASING.id, Skills.STACCATO.id, Skills.MINUET.id, Skills.FUR_ELISE.id),
        passages =
            listOf(
                builtinPassage(
                    id = "slur-and-lift",
                    title = "Slur and lift",
                    notes = "(G4/1q A4/2q B4/3q C5/4q) | D5/5h G4/1h | (E5/5q D5/4q C5/3q B4/2q) | A4/3h G4/1h",
                    tempoBpm = PHRASE_TEMPO_BPM,
                    skills = setOf(Skills.PHRASING.id),
                    rights = exerciseRights("joining notes under a slur and lifting at its end"),
                    keySignature = KeySignature.G,
                ),
                builtinPassage(
                    id = "short-and-light",
                    title = "Short and light",
                    notes = "G4/1q' G4/1q' A4/2q' A4/2q' | B4/3h G4/1h | C5/4q' C5/4q' B4/3q' B4/3q' | A4/2h G4/1h",
                    tempoBpm = STACCATO_TEMPO_BPM,
                    skills = setOf(Skills.STACCATO.id),
                    rights = exerciseRights("short, detached staccato notes"),
                    keySignature = KeySignature.G,
                ),
                chordPassage(
                    id = "minuet-in-g",
                    title = "Minuet in G",
                    right =
                        "D5/5q (G4/1e A4/2e B4/3e C5/4e) | D5/5q G4/1q' G4/1q' | " +
                            "E5/3q (C5/1e D5/2e E5/3e F#5/4e) | G5/5q G4/1q' G4/1q' | " +
                            "C5/3q (D5/4e C5/3e B4/2e A4/1e) | B4/4q (C5/5e B4/4e A4/3e G4/2e) | " +
                            "F#4/1q (G4/2e A4/3e B4/4e G4/2e) | A4/3h. | " +
                            "D5/5q (G4/1e A4/2e B4/3e C5/4e) | D5/5q G4/1q' G4/1q' | " +
                            "E5/3q (C5/1e D5/2e E5/3e F#5/4e) | G5/5q G4/1q' G4/1q' | " +
                            "C5/3q (D5/4e C5/3e B4/2e A4/1e) | B4/4q (C5/5e B4/4e A4/3e G4/2e) | " +
                            "A4/3q (B4/4e A4/3e G4/2e F#4/1e) | G4/2h.",
                    left =
                        "[G2/5 D3/1]h. | B2/3h. | C3/2h. | B2/3h. | A2/4h. | G2/5h. | D3/1h. | [D3/3 F#3/1]h. | " +
                            "[G2/5 D3/1]h. | B2/3h. | C3/2h. | B2/3h. | A2/4h. | G2/5h. | D3/1h. | [G2/5 D3/1]h.",
                    tempoBpm = MINUET_TEMPO_BPM,
                    skills = setOf(Skills.MINUET.id, Skills.PHRASING.id, Skills.STACCATO.id),
                    rights =
                        publicDomainRights(
                            origin =
                                "Minuet in G major, from the Notebook for Anna Magdalena Bach, 1725, " +
                                    "attributed to Christian Petzold",
                            basis =
                                "Written by 1725; Petzold died in 1733, so it is in the public domain. This " +
                                    "simplified left hand, the slurs and the staccato marks are our own arrangement.",
                        ),
                    piece = true,
                    keySignature = KeySignature.G,
                    timeSignature = THREE_FOUR,
                ),
                chordPassage(
                    id = "fur-elise",
                    title = "Für Elise",
                    right =
                        "E5/5s D#5/4s | (E5/5s D#5/4s E5/5s B4/2s D5/4s C5/3s) | " +
                            "A4/1e rs C4/1s E4/2s A4/3s | B4/4e rs E4/1s G#4/3s B4/4s | " +
                            "C5/5e rs E4/1s E5/5s D#5/4s | (E5/5s D#5/4s E5/5s B4/2s D5/4s C5/3s) | " +
                            "A4/1e rs C4/1s E4/2s A4/3s | B4/4e rs E4/1s C5/4s B4/3s | A4/2q.",
                    left = "re | rq. | A2/5q. | E2/5q. | A2/5q. | rq. | A2/5q. | E2/5q. | A2/5q.",
                    tempoBpm = FUR_ELISE_TEMPO_BPM,
                    skills = setOf(Skills.FUR_ELISE.id),
                    rights =
                        publicDomainRights(
                            origin = "Für Elise (Bagatelle in A minor, WoO 59), Ludwig van Beethoven, about 1810",
                            basis =
                                "Composed about 1810; Beethoven died in 1827, so it is in the public domain. This " +
                                    "simplified opening, with held left-hand notes, is our own arrangement.",
                        ),
                    piece = true,
                    keySignature = A_MINOR_KEY,
                    timeSignature = THREE_EIGHT,
                ),
            ),
    )
