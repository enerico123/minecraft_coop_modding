package com.couscous.skills.client;

import java.util.List;

import com.couscous.skills.skills.Skill;

/** Copie côté client de l'état du joueur (reçue du serveur). Aucune classe "client" ici : sûr sur un serveur. */
public final class ClientData {
    public static double money;
    public static int[] levels = new int[Skill.values().length];
    public static boolean speedOn;

    private ClientData() {}

    public static void update(double newMoney, List<Integer> newLevels, boolean newSpeedOn) {
        money = newMoney;
        speedOn = newSpeedOn;
        int[] copy = new int[Skill.values().length];
        for (int i = 0; i < copy.length && i < newLevels.size(); i++) {
            copy[i] = newLevels.get(i);
        }
        levels = copy;
    }
}
