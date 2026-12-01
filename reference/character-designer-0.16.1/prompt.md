# Codex prompt | Revise the Automaton appearance designers

Update the two existing designers in the Automatons mod for Minecraft 1.20.1 Forge. Trace the current pedestal result, worker dialog, appearance storage, eye renderer and profession layers before editing. Use the same saved appearance and eye artwork in the designer preview and on the placed worker.

## Eye styles

Keep existing Square and Slit selections compatible with saved workers. Update the existing Round style in place. Add the other five entries below to the eye shape selector. “Opening” is the existing eye size button.

| Eye shape | Opening button | Artwork |
| --- | --- | --- |
| Keyhole | Visible, disabled | Center a colored keyhole pupil on each white eye. Give it a broad head and a short, narrower stem pointing down. |
| Twin Pane | Visible, disabled | Split each eye vertically into an outer white pane and an inner colored pane. Mirror the pair across the face. |
| Crescent In | Visible, disabled | Place a colored, stepped C-shaped pupil on each white eye. The open sides face each other across the bridge. |
| Crescent Out | Visible, disabled | Mirror each Crescent In pupil in place. The open sides face the outer edges of the head. |
| Droplet | Visible, disabled | Shape the white of each eye into a teardrop with a pointed top and a broad lower half. Fit the colored pupil into the lower half. |
| Round | Enabled at 1 px, 2 px and 3 px | Draw three distinct openings. Both the whites and the colored pupil expand together around the same eye center. |

For Round, draw each opening on the face texture grid. At 1 px, show a single row with a colored center and visible white to either side. At 2 px, widen the pupil and the whites into a compact oval. At 3 px, give the whole eye a visibly taller, fuller outline, a broad colored center, and stepped corners. Use a finer pixel mask within the same model-space opening if the current texture resolution collapses the 2 px oval into bars. Check the result at the normal pedestal preview scale. Preserve the chosen eye spacing and vertical position as the opening changes.

On fixed-size styles, display “Opening: Fixed” in the disabled button. Ignore forward and backward clicks on it. Randomize must respect the fixed artwork. Returning to Round should restore the last adjustable opening. Eye color, position, spacing and Blink continue to work with these styles. Keep stored shape identifiers stable when adding the new entries.

## Physical Appearance

- Put the automaton’s actual name at the top. Title the pedestal designer **Physical Appearance** and use that label for its entry button beside the pending ordinary automaton. If the name is currently generated at collection, assign it once to the pending result and carry that same name through placement.
- Preview the bare worker on both Body and Eyes, including after Randomize, Reset and Blink. Omit sunglasses, flowers and other clothing accessories from this preview. Remove the “Eyewear hidden in preview” message.
- Restore the original Buildington-style iron bands around the shoulders, wrists and legs to the ordinary worker’s base appearance. Use the original worker texture or its version in repository history as the reference for placement and thickness. Apply the selected vanilla wood plank texture to wooden surfaces only. Keep the bands iron-colored across wood species, body shapes, previews and world rendering.
- Every automaton starts with what is the current Neutral silhouette. Roll the other eligible appearance settings once when the ordinary automaton is first crafted in the pedestal, before the player interacts. Persist that complete initial appearance separately from the current saved appearance and the designer’s working copy. Reopening the GUI or refreshing the result must reuse that roll.
- **Randomize** rerolls every setting editable in the active designer, including the silhouette in Physical Appearance. **Reset** in Physical Appearance restores every appearance setting to that individual automaton’s original crafted values. This includes wood, height, width, silhouette, eye shape, opening, color, spacing, vertical position and any other initially generated appearance fields. A saved edit must never overwrite the original roll. Reset updates the draft. Save commits it and Cancel discards it. Carry the original through item and entity serialization and world reloads. For older workers that lack an original roll, capture their existing saved appearance once as the fallback.
- Keep the existing Neutral, Masculine and Feminine body controls and doorway clearance. Retain the existing crafting recipe. Guardian results use their guardian appearance in the pedestal and remain ineligible for either designer.

## Clothing and Accessories

- Put the automaton’s actual name at the top, title the designer **Clothing and Accessories**, and show its current profession. Use the new title on the ordinary worker’s entry button and disable the button while Unassigned.
- Keep the profession’s garments fixed. Let the player recolor existing clothing and change accessories, including eyewear and flowers. Scope Randomize to the clothing colors and accessories available in this dialog.
- Pause the worker’s task while the designer is open. Release that pause on save, cancel, close or disconnect, respecting any independent work pause already in effect.

## Controls shared by both designers

- Offer all 16 vanilla dye colors for eye color, garment colors and every dyeable accessory. Keep skin selection as vanilla wood species with recognizable plank grain.
- List buttons cycle forward on left-click and backward on right-click, wrapping at both ends. Play the usual Minecraft GUI button click exactly once per successful activation, including reverse cycling. Disabled controls stay silent.
- Remove **Turn** and retain **Blink**. Reflow the remaining buttons. Match the stepped pixel corners, highlights and shadows of the mod’s Minecraft-style dialog borders.

## Verify in game

Craft an ordinary worker and record its name and initial settings. Randomize, save, reopen and reset. Compare every field to the first roll. Check Cancel after Reset and repeat after reloading the world. Cycle through the five fixed-size eye styles in both directions, then return to Round and compare all three openings at the same spacing. Check both crescent orientations and compare the placed worker to its preview. Try contrasting wood species and verify the iron bands against the original Buildington. Assign a profession, change its uniform colors and accessories, and confirm that closing the designer returns the worker to its previous activity. Run the repository’s usual build and report what was verified in-game.
