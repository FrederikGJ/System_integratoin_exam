# AGENTS.md

Kodekonventioner for dette repo. De gælder for al kode, uanset sprog og API, og for både gruppens medlemmer og AI-agenter.

## 1. Én dansk kommentar over hver funktion

Hver funktion og metode har én kort kommentar på dansk lige over definitionen. Kommentaren beskriver *hvad* funktionen gør, ikke *hvordan*, og fylder normalt én linje.

```python
# Finder det højeste bud på en auktion
def find_highest_bid(auction_id):
    ...
```

## 2. Højst 150 linjer per funktion

En funktion eller metode må fylde fra 0 til 150 linjer, talt fra signaturen til sidste linje. Bliver den længere, opdeles den i hjælpefunktioner med beskrivende navne. Hjælpefunktionerne følger de samme regler som alle andre funktioner, også regel 1.

150 linjer er et loft, ikke et mål.

## 3. Læsbare navne

Variabel- og funktionsnavne skal kunne forstås af en reviewer uden at læse resten af koden. Skriv navnet ud i stedet for at forkorte det.

| Undgå      | Skriv i stedet         |
|------------|------------------------|
| `n = 1`    | `number = 1`           |
| `b`        | `highest_bid`          |
| `calc()`   | `calculate_shard_id()` |
