Ce projet analyse un texte de l’univers Harry Potter pour détecter les personnages, créatures et sorts, puis identifie de manière naïve quels personnages ou créatures sont “magiques”.
Les résultats sont stockés dans un fichier texte (resultats_magie) et mis à jour dans une ontologie OWL (harry.owl) grâce à l’OWL API (tout deux sont creé automatiquement).

Pour lancer le code nous utilisons un fichier build.xml, ainsi il suffit de se mettre a la racine du code et lancer :

ant compile

ant runIntel 

pour l'approche intelligente. 

Et pour l'approche naïve : 

ant runNaif
