---
navigation:
  title: "Farmington"
  parent: "professions/index.md"
  position: 5
  icon: "minecraft:iron_hoe"
categories:
  - "professions"
---

# Farmington

Farmingtons prepare soil, plant crops, harvest them when ripe and replant.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:5,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{farmington:{hat:'tan',shirt:'cream',overalls:'denim',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Assign one to a completed **Farm** and supply a **hoe**, planting stock, **one water bucket** and **one glass block**. They turn dirt or grass into farmland themselves.

## Choose your crops

The Totem's **Settings** has three sample slots: **Left**, **Middle** and **Right**. Each controls a three-row strip of the field.

| Put in the selector | Crop |
| --- | --- |
| Wheat or Wheat Seeds | Wheat |
| Carrot | Carrots |
| Potato | Potatoes |
| Beetroot or Beetroot Seeds | Beetroot |

Click a selector with a crop sample on your cursor to choose it. Click with an empty cursor to remove the selection and disable planting in that strip. The crop label beneath Left, Middle or Right updates automatically. Samples are not consumed. Put planting supplies in the site's storage as well. Use the same crop in all three slots for one large crop, or mix them.

When you change a selection, the Farmington lets existing crops ripen before harvesting and replacing them. Bone meal use is optional.

## The field

The standard field is **9×9**, divided into three **3×9 strips**. Water occupies the center block, with glass above it to keep workers out, leaving **80 crop spaces**.

Suitable existing farmland can be adopted, including farmland you add after the initial survey. Farmers check loaded ground within the Totem's range in small batches; allow a survey cycle for new plots to appear. Protected ground, building footprints and another Farm's assigned plots are excluded. Adding farmland preserves the existing strip assignments and crop selections. Farmers share the field and keep enough planting stock to replant. Dead Crops are cleared and replaced; they give no harvest.

Breaking a farmland **soil block** removes that position from the Farmingtons' remembered field, including its strip assignment, pending replanting and worker claim. They stop targeting the removed plot, and it stays forgotten after a reload. Harvesting only the crop above it keeps the farmland recorded. If you hoe a new farmland block there later, the regular survey can discover it again.

[Farmer's Shed](../worksites/farm.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Farmer's Shed](../worksites/farm.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Hat, shirt, overalls and boots vary independently between workers. [Pink hats, blue shirts, denim and canvas overalls are included.](index.md#personal-outfits)
