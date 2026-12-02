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
                    notes = "(G4q A4q B4q C5q) | D5h G4h | (E5q D5q C5q B4q) | A4h G4h",
                    tempoBpm = PHRASE_TEMPO_BPM,
                    skills = setOf(Skills.PHRASING.id),
                    rights = exerciseRights("joining notes under a slur and lifting at its end"),
                    keySignature = KeySignature.G,
                ),
                builtinPassage(
                    id = "short-and-light",
                    title = "Short and light",
                    notes = "G4q' G4q' A4q' A4q' | B4h G4h | C5q' C5q' B4q' B4q' | A4h G4h",
                    tempoBpm = STACCATO_TEMPO_BPM,
                    skills = setOf(Skills.STACCATO.id),
                    rights = exerciseRights("short, detached staccato notes"),
                    keySignature = KeySignature.G,
                ),
                chordPassage(
                    id = "minuet-in-g",
                    title = "Minuet in G",
                    right =
                        "D5q (G4e A4e B4e C5e) | D5q G4q' G4q' | E5q (C5e D5e E5e F#5e) | G5q G4q' G4q' | " +
                            "C5q (D5e C5e B4e A4e) | B4q (C5e B4e A4e G4e) | F#4q (G4e A4e B4e G4e) | A4h. | " +
                            "D5q (G4e A4e B4e C5e) | D5q G4q' G4q' | E5q (C5e D5e E5e F#5e) | G5q G4q' G4q' | " +
                            "C5q (D5e C5e B4e A4e) | B4q (C5e B4e A4e G4e) | A4q (B4e A4e G4e F#4e) | G4h.",
                    left =
                        "[G2 D3]h. | B2h. | C3h. | B2h. | A2h. | G2h. | D3h. | [D3 F#3]h. | " +
                            "[G2 D3]h. | B2h. | C3h. | B2h. | A2h. | G2h. | D3h. | [G2 D3]h.",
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
                        "E5s D#5s | (E5s D#5s E5s B4s D5s C5s) | A4e rs C4s E4s A4s | B4e rs E4s G#4s B4s | " +
                            "C5e rs E4s E5s D#5s | (E5s D#5s E5s B4s D5s C5s) | A4e rs C4s E4s A4s | " +
                            "B4e rs E4s C5s B4s | A4q.",
                    left = "re | rq. | A2q. | E2q. | A2q. | rq. | A2q. | E2q. | A2q.",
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
