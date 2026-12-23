package fr.raptroyal.ui;

/** Services fournis par la plateforme (Android ou ordinateur) à l'interface du jeu. */
public interface Platform {
    /** Bouton pause : proposer de quitter la partie. */
    void requestQuit();

    boolean tutorialSeen();

    void markTutorialSeen();

    /** Distance de caméra choisie : 0 proche, 1 moyenne, 2 large. */
    default int cameraView() {
        return 0;
    }

    default boolean soundOn() {
        return true;
    }

    /** Plateforme sans action réelle (captures d'écran). */
    Platform NONE = new Platform() {
        @Override
        public void requestQuit() {
        }

        @Override
        public boolean tutorialSeen() {
            return true;
        }

        @Override
        public void markTutorialSeen() {
        }
    };
}
