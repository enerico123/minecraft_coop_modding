// Recette de l'orbe du Kamehameha (l'item vient du mod Java enerico_kamehameha).
ServerEvents.recipes(event => {
  event.shaped('enerico_kamehameha:kamehameha', [
    'DND',
    'NPN',
    'DND'
  ], {
    D: 'minecraft:diamond',
    N: 'minecraft:nether_star',
    P: 'enerico_pierre:pierre_test'
  })
})
