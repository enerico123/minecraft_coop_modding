// ============================================================
// KO / réanimation — par Couscous_taijine
// Dossier : kubejs/server_scripts/   (rechargement à chaud avec /reload)
//
// - Quand tu devrais mourir ET qu'un équipier valide est connecté,
//   tu tombes KO au lieu de mourir.
// - Un équipier (pas KO) reste ACCROUPI à moins de 2,5 blocs pendant 5 s
//   pour te réanimer.
// - Tu peux abandonner : reste accroupi 5 s (tant que personne ne t'aide).
// - Tu meurs aussi si le temps max est écoulé, ou si plus personne
//   (non KO) ne peut t'aider.
// ============================================================

const MODE_TEST = false          // true = le KO marche même seul (pour tester). Remets false avant la PR !
const REANIM_SECONDES = 5        // durée de la réanimation
const ABANDON_SECONDES = 5       // durée pour abandonner (accroupi)
const KO_MAX_SECONDES = 120      // temps max KO avant de mourir
const DISTANCE_MAX_SQ = 6.25     // 2,5 blocs (au carré)

// Clés stockées sur le joueur (préfixées avec mon pseudo)
const K_KO = 'couscous_taijine_ko'
const K_MORT = 'couscous_taijine_mort_voulue'
const K_REANIM = 'couscous_taijine_reanim'
const K_ABANDON = 'couscous_taijine_abandon'
const K_TEMPS = 'couscous_taijine_temps_ko'

// Joueurs connectés, vivants, pas KO, autres que "player"
function equipiers(player) {
  const liste = []
  player.server.players.forEach(p => {
    if (p.username !== player.username
        && p.isAlive()
        && !p.isSpectator()
        && !p.persistentData.getBoolean(K_KO)) {
      liste.push(p)
    }
  })
  return liste
}

// Message dans la barre d'action (au-dessus de la hotbar)
function barre(player, texte, couleur) {
  player.server.runCommandSilent(
    `title ${player.username} actionbar {"text":"${texte}","color":"${couleur}"}`
  )
}

function mettreKO(player) {
  const d = player.persistentData
  d.putBoolean(K_KO, true)
  d.putInt(K_REANIM, 0)
  d.putInt(K_ABANDON, 0)
  d.putInt(K_TEMPS, 0)
  player.setHealth(4)
  player.setRemainingFireTicks(0)
  // quelques secondes d'invincibilité pour laisser les autres réagir
  player.potionEffects.add('minecraft:resistance', 100, 4, false, false)
  player.tell(Text.red(`Tu es KO ! Un équipier doit rester accroupi à côté de toi ${REANIM_SECONDES} s pour te réanimer.`))
  player.server.tell(Text.red(`💀 ${player.username} est KO ! Allez le réanimer !`))
}

function mourir(player, raison) {
  player.persistentData.putBoolean(K_MORT, true)   // laisse passer la vraie mort
  player.tell(Text.darkRed(raison))
  player.server.runCommandSilent(`kill ${player.username}`)
}

function reanimer(player, aidant) {
  const d = player.persistentData
  d.putBoolean(K_KO, false)
  d.putInt(K_REANIM, 0)
  d.putInt(K_ABANDON, 0)
  d.putInt(K_TEMPS, 0)
  player.setHealth(8)
  player.potionEffects.add('minecraft:regeneration', 100, 1, false, true)
  player.potionEffects.add('minecraft:resistance', 60, 4, false, false)
  player.tell(Text.green(`Tu as été réanimé par ${aidant.username} !`))
  player.server.tell(Text.green(`✅ ${aidant.username} a réanimé ${player.username} !`))
}

// --- Au lieu de mourir : KO (sauf si personne ne peut aider) ---
EntityEvents.death('player', event => {
  const player = event.entity
  const d = player.persistentData

  const vraieMort = d.getBoolean(K_MORT) || d.getBoolean(K_KO)
  const personneNePeutAider = !MODE_TEST && equipiers(player).length === 0

  if (vraieMort || personneNePeutAider) {
    // mort normale : on remet les compteurs à zéro
    d.putBoolean(K_KO, false)
    d.putBoolean(K_MORT, false)
    return
  }

  event.cancel()   // on annule la mort
  mettreKO(player)
})

// --- Gestion du KO (2 fois par seconde) ---
PlayerEvents.tick(event => {
  const player = event.player
  if (player.server.tickCount % 10 !== 0) return

  const d = player.persistentData
  if (!d.getBoolean(K_KO)) return

  const eq = equipiers(player)
  if (!MODE_TEST && eq.length === 0) {
    mourir(player, `Plus personne ne peut t'aider...`)
    return
  }

  // Effets du KO : immobile, sans force, brille à travers les murs
  player.potionEffects.add('minecraft:slowness', 25, 6, false, false)
  player.potionEffects.add('minecraft:weakness', 25, 4, false, false)
  player.potionEffects.add('minecraft:mining_fatigue', 25, 4, false, false)
  player.potionEffects.add('minecraft:glowing', 25, 0, false, false)

  // Temps max
  const temps = d.getInt(K_TEMPS) + 1
  d.putInt(K_TEMPS, temps)
  if (temps >= KO_MAX_SECONDES * 2) {
    mourir(player, `Tu t'es vidé de ton sang...`)
    return
  }

  // Un équipier accroupi tout près ?
  let aidant = null
  eq.forEach(p => {
    if (!aidant && p.shiftKeyDown && p.level === player.level
        && p.distanceToSqr(player) <= DISTANCE_MAX_SQ) {
      aidant = p
    }
  })

  if (aidant) {
    d.putInt(K_ABANDON, 0)
    const n = d.getInt(K_REANIM) + 1
    d.putInt(K_REANIM, n)
    if (n >= REANIM_SECONDES * 2) {
      reanimer(player, aidant)
      return
    }
    barre(player, `Réanimation... ${Math.floor(n / 2)}/${REANIM_SECONDES} s`, 'green')
  } else {
    d.putInt(K_REANIM, 0)
    if (player.shiftKeyDown) {
      // le joueur KO veut abandonner
      const a = d.getInt(K_ABANDON) + 1
      d.putInt(K_ABANDON, a)
      if (a >= ABANDON_SECONDES * 2) {
        mourir(player, `Tu as abandonné.`)
        return
      }
      barre(player, `Abandon... ${Math.floor(a / 2)}/${ABANDON_SECONDES} s (relache Maj pour annuler)`, 'dark_red')
    } else {
      d.putInt(K_ABANDON, 0)
      const reste = KO_MAX_SECONDES - Math.floor(temps / 2)
      barre(player, `KO - attends un equipier (${reste} s) - Maj ${ABANDON_SECONDES} s pour abandonner`, 'red')
    }
  }
})
