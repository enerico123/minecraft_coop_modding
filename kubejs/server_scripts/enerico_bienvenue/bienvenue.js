// Mod : enerico_bienvenue — message de bienvenue à la connexion
PlayerEvents.loggedIn(event => {
  event.player.tell(Text.gold(`Bienvenue ${event.player.username}, déployé automatiquement !`))
})
