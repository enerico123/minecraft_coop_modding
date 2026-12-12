BlockEvents.rightClicked(event => {
  if (event.block.id === 'minecraft:dirt') {
    event.block.set('minecraft:water')
  }
})