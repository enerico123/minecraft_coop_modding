// Craft : seau d'eau au-dessus d'un bâton
ServerEvents.recipes(event => {
  event.shaped('minecraft:fishing_rod', [
    'B',
    'S'
  ], {
    B: 'minecraft:water_bucket',
    S: 'minecraft:stick'
  }).id('kubejs:couscous_taijine_canne_a_peche')
    .replaceIngredient('minecraft:water_bucket', 'minecraft:bucket')
})