package fr.erpmaison;

import fr.erpmaison.service.Slugs;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Un nom d'organisation devient un identifiant lisible pour les adresses. */
class SlugsTest {

    @Test
    void enleveLesAccentsLesEspacesEtLesMajuscules() {
        assertThat(Slugs.depuis("Aiki-Jutsu Ciney")).isEqualTo("aiki-jutsu-ciney");
        assertThat(Slugs.depuis("Club de Judo d'Émines")).isEqualTo("club-de-judo-d-emines");
        assertThat(Slugs.depuis("  ***  ")).isEqualTo("organisation");
    }
}
