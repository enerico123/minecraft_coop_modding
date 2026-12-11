PlayerEvents.loggedIn(event => {
  event.player.tell(Text.gold(`Bienvenue ${event.player.username} sur la survie des potes !`))
})