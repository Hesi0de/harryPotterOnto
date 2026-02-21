import gate.*;
import gate.creole.*;
import gate.util.persistence.PersistenceManager;
import org.apache.log4j.Logger;
import org.apache.log4j.Level;
import java.io.File;
import java.io.PrintWriter;
import java.util.*;

// OWL API
import org.semanticweb.owlapi.apibinding.OWLManager;
import org.semanticweb.owlapi.model.*;

public class DetectionMagieNaive {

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

        // --- Récupération des annotations Lookup ---
        AnnotationSet allAnnots = doc.getAnnotations("Output");
        AnnotationSet lookups = allAnnots.get("Lookup");

        Map<String, Long[]> entites = new HashMap<>();
        List<Annotation> sorts = new ArrayList<>();

        for (Annotation ann : lookups) {
            String major = (String) ann.getFeatures().get("majorType");
            if (major == null) continue;

            Long start = ann.getStartNode().getOffset();
            Long end = ann.getEndNode().getOffset();
            String text = doc.getContent().getContent(start, end).toString().trim();

            if (text.isEmpty()) continue;

            if (major.equalsIgnoreCase("personnages") ||
                major.equalsIgnoreCase("personnage") ||
                major.equalsIgnoreCase("creature") ||
                major.equalsIgnoreCase("creatures") ||
                major.equalsIgnoreCase("animal") ||
                major.equalsIgnoreCase("animaux")) {

                // éviter doublons (Harry Potter ≈ Harry_Potter)
                entites.putIfAbsent(text, new Long[]{start, end});
            }
            else if (major.equalsIgnoreCase("sort") || major.equalsIgnoreCase("sorts")) {
                sorts.add(ann);
            }
        }

        System.out.println("→ Entités détectées : " + entites.size());
        System.out.println("→ Sorts détectés : " + sorts.size());

        // --- Détection magique naïve ---
        Set<String> magiques = new HashSet<>();

        for (Map.Entry<String, Long[]> e : entites.entrySet()) {
            String nom = e.getKey();
            Long pStart = e.getValue()[0];
            Long pEnd = e.getValue()[1];

            for (Annotation sort : sorts) {
                Long sStart = sort.getStartNode().getOffset();
                Long sEnd = sort.getEndNode().getOffset();

                // Distance max = 100 caractères
                if (Math.abs(pStart - sStart) < 100 || Math.abs(pEnd - sEnd) < 100) {
                    magiques.add(nom);
                }
            }
        }

        // --- Résultats console + fichier ---
        System.out.println("\n——— Classification naïve ——–");
        PrintWriter out = new PrintWriter("resultats_magie.txt");
        for (String nom : entites.keySet()) {
            boolean magique = magiques.contains(nom);
            String ligne = nom + " → " + (magique ? "magique" : "non-magique");
            System.out.println(ligne);
            out.println(ligne);
        }
        out.close();
        System.out.println("\n✅ Résultats enregistrés dans resultats_magie.txt");
        // ====================================================================
        // ========  Peuplement de l'ontologie avec OWL API  ===================
        // ====================================================================

        System.out.println("\n🧩 Peuplement de l’ontologie harryNaif.owl...");

        OWLOntologyManager manager = OWLManager.createOWLOntologyManager();
        File ontologyFile = new File("data/harryNaif.owl");

        OWLOntology ontology;
        if (ontologyFile.exists()) {
            ontology = manager.loadOntologyFromOntologyDocument(ontologyFile);
        } else {
            ontology = manager.createOntology(IRI.create("http://example.org/harryNaif.owl"));
        }

        OWLDataFactory factory = manager.getOWLDataFactory();

        // Classes
        OWLClass classePersonnage = factory.getOWLClass(IRI.create("http://example.org/harryNaif.owl#Personnage"));
        OWLClass classeCreature   = factory.getOWLClass(IRI.create("http://example.org/harryNaif.owl#Creature"));

        // Propriétés
        OWLDataProperty estMagique  = factory.getOWLDataProperty(IRI.create("http://example.org/harryNaif.owl#estMagique"));
        OWLDataProperty estNonMagique  = factory.getOWLDataProperty(IRI.create("http://example.org/harryNaif.owl#estNonMagique"));

        OWLDataProperty estCreature = factory.getOWLDataProperty(IRI.create("http://example.org/harryNaif.owl#estCreature"));

        // Peuplement des entités
        for (String nom : entites.keySet()) {
            String nomID = nom.replaceAll("\\s+", "_");

            OWLNamedIndividual individu = factory.getOWLNamedIndividual(
                    IRI.create("http://example.org/harryNaif.owl#" + nomID));

            OWLClass type = classePersonnage;
            boolean isCreature = false;

            // Détection simple d’une créature par le nom
            if (nom.toLowerCase().contains("chat") || 
                nom.toLowerCase().contains("chien") || 
                nom.toLowerCase().contains("dragon") ||
                nom.toLowerCase().contains("hibou") ||
                nom.toLowerCase().contains("araignée")) {
                type = classeCreature;
                isCreature = true;
            }

            // Ajout de l’appartenance à la classe
            manager.addAxiom(ontology, factory.getOWLClassAssertionAxiom(type, individu));

            // Ajout des propriétés booléennes
            boolean magique = magiques.contains(nom);
           
                manager.addAxiom(ontology,
                        factory.getOWLDataPropertyAssertionAxiom(estMagique, individu, magique));
                manager.addAxiom(ontology,
                    factory.getOWLDataPropertyAssertionAxiom(estNonMagique, individu, !magique));

           

            manager.addAxiom(ontology,
                    factory.getOWLDataPropertyAssertionAxiom(estCreature, individu, isCreature));
        }

        // Sauvegarde finale
        manager.saveOntology(ontology, IRI.create(ontologyFile.toURI()));
        System.out.println("✅ Ontologie mise à jour : " + ontologyFile.getAbsolutePath());
   }
}
