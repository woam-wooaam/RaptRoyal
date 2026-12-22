package fr.raptroyal.net;

import fr.raptroyal.game.Input;
import fr.raptroyal.game.World;

/** Une partie en cours, vue depuis l'appareil local (solo, hôte ou client). */
public interface GameSession {
    /** Fait avancer la partie de dt secondes (appelé par le fil de jeu). */
    void update(float dt);

    World world();

    /** Identifiant du joueur local, ou -1 tant qu'il n'est pas connu. */
    int localId();

    /** Commandes locales : l'interface écrit dedans sous synchronized(input). */
    Input localInput();

    /** Ligne d'état affichée en bas de l'écran (IP de l'hôte, connexion...). */
    String statusLine();

    void close();

    /** Met la partie en pause (solo uniquement : sans effet en réseau). */
    default void setPaused(boolean paused) {
    }
}
