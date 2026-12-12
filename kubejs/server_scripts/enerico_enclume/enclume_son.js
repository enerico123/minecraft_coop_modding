// Joue un son personnalisé quand un joueur pose une enclume (normale, ébréchée, endommagée).
const ENCLUMES = [
  'minecraft:anvil',
  'minecraft:chipped_anvil',
  'minecraft:damaged_anvil'
]

BlockEvents.placed(event => {
  const block = event.block
  if (!ENCLUMES.includes(String(block.id))) return

  // /playsound <son> <catégorie> <joueurs> <x> <y> <z> <volume> <pitch>
  // Volume 1 = audible à ~16 blocs, avec atténuation selon la distance (son 3D).
  event.server.runCommandSilent(
    `playsound enerico_enclume:pose block @a ${block.x + 0.5} ${block.y + 0.5} ${block.z + 0.5} 1 1`
  )
})
