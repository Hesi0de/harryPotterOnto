import gate.*;
import gate.creole.*;
import gate.util.persistence.PersistenceManager;
import org.apache.log4j.Logger;
import org.apache.log4j.Level;
import java.io.File;
import java.io.PrintWriter;
import java.util.*;
import java.net.URL;

// OWL API
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.model.*;

public class DetectionMagie {

    public static void main(String[] args) throws Exception {

        // --- Réduction du bruit de log GATE ---
        Logger.getRootLogger().setLevel(Level.ERROR);
        Gate.init();

        // --- Chargement du .gapp ---
        File appFile = new File("data/harrypotter.gapp");
        System.out.println("Chargement de l’application : " + appFile.getAbsolutePath());
        CorpusController controller = (CorpusController) PersistenceManager.loadObjectFromFile(appFile);

        // --- Chargement du texte ---
        Corpus corpus = Factory.newCorpus("CorpusMagie");
        File file = new File("data/hpfull.txt");
        Document doc = Factory.newDocument(file.toURI().toURL());
        corpus.add(doc);
        controller.setCorpus(corpus);

        controller.execute();

        // --- Récupération des phrases ---
        AnnotationSet phrases = doc.getAnnotations().get("Sentence");

        // --- Listes d’indices ---
        List<String> houses = Arrays.asList("Gryffindor", "Slytherin", "Ravenclaw", "Hufflepuff");
        List<String> magicCourses = Arrays.asList(
                "Charms", "Transfiguration", "Potions",
                "Defence Against the Dark Arts", "Herbology",
                "Divination", "History of Magic", "Flying", "Astronomy"
        );
        List<String> magicPlaces = Arrays.asList("Hogwarts", "School of Witchcraft", "castle");

        // --- Récupération des annotations Lookup ---
        AnnotationSet outputSet = doc.getAnnotations("Output");
        AnnotationSet lookups = outputSet.get("Lookup");

        Map<String, Long[]> entites = new LinkedHashMap<>();
        List<Annotation> sorts = new ArrayList<>();

        for (Annotation ann : lookups) {
            Object majorObj = ann.getFeatures().get("majorType");
            String major = majorObj == null ? "" : majorObj.toString();

            Long start = ann.getStartNode().getOffset();
            Long end = ann.getEndNode().getOffset();
            String text = doc.getContent().getContent(start, end).toString().trim();
            if (text.isEmpty()) continue;

            // ---- PERSONNAGES UNIQUEMENT ----
            if (major.equalsIgnoreCase("personnages") ||
                major.equalsIgnoreCase("personnage") ||
                major.equalsIgnoreCase("person")) {

                entites.putIfAbsent(text, new Long[]{start, end});
            } else if (major.equalsIgnoreCase("sort") ||
                       major.equalsIgnoreCase("sorts") ||
                       major.equalsIgnoreCase("spell") ||
                       major.equalsIgnoreCase("spells") ||
                       major.equalsIgnoreCase("lookup_spell")) {
                sorts.add(ann);
            }
        }

        System.out.println("→ Entités détectées : " + entites.size());
        System.out.println("→ Sorts détectés : " + sorts.size());

        // --- Association entités → phrases ---
        Map<String, List<String>> contexteParEntite = new HashMap<>();
        for (String nom : entites.keySet()) {
            contexteParEntite.put(nom, new ArrayList<>());
        }

        for (Annotation ann : lookups) {
            String major = (String) ann.getFeatures().get("majorType");
            if (major == null) continue;

            if (!major.equalsIgnoreCase("personnages") &&
                !major.equalsIgnoreCase("personnage") &&
                !major.equalsIgnoreCase("person"))
                continue;

            Long start = ann.getStartNode().getOffset();
            String nom = doc.getContent().getContent(
                    ann.getStartNode().getOffset(),
                    ann.getEndNode().getOffset()
            ).toString().trim();

            Annotation phrase = null;
            if (!phrases.getCovering("Sentence", start, start).isEmpty()) {
                phrase = phrases.getCovering("Sentence", start, start).iterator().next();
                String phraseTexte = doc.getContent().getContent(
                        phrase.getStartNode().getOffset(),
                        phrase.getEndNode().getOffset()
                ).toString();
                contexteParEntite.get(nom).add(phraseTexte);
            }
        }

        // --- Détection magique ---
        Set<String> magiques = new HashSet<>();

        for (String nom : entites.keySet()) {
            boolean estMagique = false;
            List<String> phrasesNom = contexteParEntite.get(nom);

            for (String phrase : phrasesNom) {
                // Sorts
                for (Annotation sort : sorts) {
                    Long sStart = sort.getStartNode().getOffset();
                    AnnotationSet covering = phrases.getCovering("Sentence", sStart, sStart);
                    if (!covering.isEmpty()) {
                        Annotation phraseSort = covering.iterator().next();
                        String phraseSortText = doc.getContent().getContent(
                                phraseSort.getStartNode().getOffset(),
                                phraseSort.getEndNode().getOffset()
                        ).toString();
                        if (phrase.equals(phraseSortText)) {
                            estMagique = true;
                            break;
                        }
                    }
                }
                if (estMagique) break;

                // Maisons
                for (String h : houses) {
                    if (phrase.contains(h)) { estMagique = true; break; }
                }
                if (estMagique) break;

                // Cours
                for (String c : magicCourses) {
                    if (phrase.contains(c)) { estMagique = true; break; }
                }
                if (estMagique) break;

                // Lieux
                for (String l : magicPlaces) {
                    if (phrase.contains(l)) { estMagique = true; break; }
                }
                if (estMagique) break;
            }

            if (estMagique) magiques.add(nom);
        }

        PrintWriter out = new PrintWriter("resultats_magie.txt");
        for (String nom : entites.keySet()) {
            boolean magique = magiques.contains(nom);
            String ligne = nom + " → " + (magique ? "magique" : "non-magique");
            System.out.println(ligne);
            out.println(ligne);
        }
        out.close();
        System.out.println("\n✅ Résultats enregistrés dans resultats_magie.txt");

        // --- Ontologie simplifiée ---
        System.out.println("\n🧩 Peuplement de l’ontologie harryIntel.owl...");
        OWLOntologyManager manager = OWLManager.createOWLOntologyManager();
        File ontologyFile = new File("data/harryIntel.owl");

        OWLOntology ontology;
        if (ontologyFile.exists()) {
            ontology = manager.loadOntologyFromOntologyDocument(ontologyFile);
        } else {
            ontology = manager.createOntology(IRI.create("http://example.org/harryIntel.owl"));
        }

        OWLDataFactory factory = manager.getOWLDataFactory();

        // Classes principales
        OWLClass classePersonnage = factory.getOWLClass(IRI.create("http://example.org/harryIntel.owl#Personnage"));
        OWLClass classeMagique = factory.getOWLClass(IRI.create("http://example.org/harryIntel.owl#Magique"));
        OWLClass classeNonMagique = factory.getOWLClass(IRI.create("http://example.org/harryIntel.owl#NonMagique"));

        // Définir Magique et NonMagique comme sous-classes de Personnage
        manager.addAxiom(ontology, factory.getOWLSubClassOfAxiom(classeMagique, classePersonnage));
        manager.addAxiom(ontology, factory.getOWLSubClassOfAxiom(classeNonMagique, classePersonnage));

        for (String nom : entites.keySet()) {

            // Création de l'individu
            String nomID = nom.replaceAll("\\s+", "_");
            OWLNamedIndividual individu = factory.getOWLNamedIndividual(
                    IRI.create("http://example.org/harryIntel.owl#" + nomID)
            );

            // Tous les individus sont de type Personnage
            manager.addAxiom(ontology,
                    factory.getOWLClassAssertionAxiom(classePersonnage, individu));

            // Selon magique / non-magique → type dans ontologie
            boolean estMagiqueBoolean = magiques.contains(nom);

            if (estMagiqueBoolean) {
                manager.addAxiom(ontology,
                        factory.getOWLClassAssertionAxiom(classeMagique, individu));
            } else {
                manager.addAxiom(ontology,
                        factory.getOWLClassAssertionAxiom(classeNonMagique, individu));
            }
        }

        manager.saveOntology(ontology, IRI.create(ontologyFile.toURI()));
        System.out.println("✅ Ontologie mise à jour : " + ontologyFile.getAbsolutePath());

    }
}
