# Handbook authoring

The handbook ships inside the Automatons JAR and opens with the Handbook item. Install GuideME 20.1.15 on the client and dedicated server. The canonical pages, images and scenes live under `src/main/resources/assets/automatons/guides/automatons/handbook/`.

To edit and preview, run `gradlew.bat -PguidePreview runClient`, edit the source files, press F3+T and reopen the book. Run `python tools/validate_handbook.py` and rebuild the JAR to distribute changes.

If an existing instance shows old pages, back up its `resourcepacks/Automatons-Guide` folder and disable that pack under Options → Resource Packs. Keep the backup for any custom pages. The installer leaves existing packs and resource selections intact.

## Content and links

Frontmatter `navigation.parent` is guide-root-relative, while Markdown links and image/structure sources are relative to the current page. Every navigation parent must exist and parents must not form a cycle. Use explicit `<a name="supplies" />` for stable fragment links. Associate relevant items using `item_ids`; keep each item associated with one useful destination. Indexed destinations make item-tooltip navigation work.

`<Recipe id="automatons:automaton" />` takes a **recipe ID**. `<RecipeFor id="automatons:automaton" />` takes an **item ID**. The coincident names in this example do not make the two interchangeable. Recipe layouts use the current RecipeManager. `Handbook` adds the custom CreationRecipe through the public `RecipeTypeMappingSupplier` and `LytStandardRecipeBox` APIs, reading the six actual ingredient entries and output. Never substitute ingredient screenshots or separately maintained costs for a live recipe.

Tags use the pinned compiler syntax: quoted IDs/numbers/vectors, literal booleans such as `interactive={true}`, and `tag="{...}"` SNBT for item metadata. This is not HTML, CSS or React. Use symbolic/default text colors for readability. GuideME 20.1.15's actual client fixes its theme to light mode; a dark-theme toggle is not exposed by that release, so testing a second theme is unavailable without changing the dependency.

## Scenes and images

Only when a blueprint changes, run `python tools/author_handbook.py` to convert the five current worksite JSON blueprints into compressed **vanilla structure NBT** in the embedded handbook. This exporter writes only scene assets and their manifest, never pages or screenshots. GuideME cannot import Sponge `.schem` directly. The exporter retains real state properties and dimensions, inserts the matching Totem at the actual anchor, and writes a hash/source manifest. Item frames are omitted from these static structure previews and that omission is explained in the book; build costs still include them. Two additional scenes demonstrate the home/worksite relationship and the actual four-corner Infuser block entity. They render in GuideME's scene level, not a live Network.

Capture GUI illustrations from the packaged game, keep labels legible, and update them whenever controls change. Keep captures under the handbook image directory and reference them with relative Markdown links. Do not regenerate, redraw or resample the user's supplied Lumite PNGs when updating documentation.

## Package verification

Run `python tools/verify_machine_package.py` after building. It checks every guide file against the release JAR. An isolated client review uses the packaged guide.

## Pinned source references

- [GuideBuilder and registration](https://github.com/AppliedEnergistics/GuideME/blob/v20.1.15/src/main/java/guideme/GuideBuilder.java)
- [Common open API](https://github.com/AppliedEnergistics/GuideME/blob/v20.1.15/src/main/java/guideme/GuidesCommon.java)
- [Frontmatter](https://github.com/AppliedEnergistics/GuideME/blob/v20.1.15/src/main/java/guideme/compiler/Frontmatter.java) and [tag compilers](https://github.com/AppliedEnergistics/GuideME/tree/v20.1.15/src/main/java/guideme/compiler/tags)
- [Recipe extension](https://github.com/AppliedEnergistics/GuideME/blob/v20.1.15/src/main/java/guideme/compiler/tags/RecipeTypeMappingSupplier.java) and [scene API](https://github.com/AppliedEnergistics/GuideME/tree/v20.1.15/src/main/java/guideme/scene)
- [Live preview](https://github.com/AppliedEnergistics/GuideME/blob/v20.1.15/docs/docs/40-live-preview.md) and [translation](https://github.com/AppliedEnergistics/GuideME/blob/v20.1.15/docs/docs/60-translation.md)

Use these 20.1.15 signatures over newer online examples. In particular use ResourceLocation, NBT and Recipe, not Identifier, data components or RecipeHolder.
