"""Original multi-turn conversations; prompts in the target language.
Each turn supplies a Portuguese communication goal and model responses.
"""
SCENARIOS = [
("fr","A1","cafe","Au café",[
 ("Bonjour ! Qu’est-ce que vous prenez ?","Peça um café.",["Je voudrais un café, s’il vous plaît.","Un café, s’il vous plaît."]),
 ("Avec du lait ou sans lait ?","Diga que quer sem leite.",["Sans lait, merci.","Je le voudrais sans lait."]),
 ("Vous payez comment ?","Diga que vai pagar com cartão.",["Je paie par carte.","Par carte, s’il vous plaît."])]),
("fr","A2","gare","Un billet de train",[
 ("Bonjour, vous allez où ?","Diga que vai a Lyon.",["Je vais à Lyon.","À Lyon."]),
 ("Vous voulez un aller simple ou un aller-retour ?","Peça ida e volta.",["Je voudrais un aller-retour.","Un aller-retour, s’il vous plaît."]),
 ("Le train part à neuf heures. Ça vous convient ?","Confirme e pergunte a plataforma.",["Oui, de quel quai part le train ?","Oui, il part de quel quai ?"])]),
("fr","B1","design","Un entretien de travail",[
 ("Parlez-moi de votre expérience.","Diga que trabalha com design há cinco anos.",["Je travaille dans le design depuis cinq ans.","Je fais du design depuis cinq ans."]),
 ("Quels types de projets réalisez-vous ?","Diga que cria sites e interfaces.",["Je crée des sites web et des interfaces.","Je conçois des sites web et des interfaces."]),
 ("Pourquoi souhaitez-vous rejoindre notre équipe ?","Diga que quer aprender e trabalhar em equipe.",["Je veux apprendre et travailler en équipe.","J’aimerais apprendre et travailler en équipe."])]),
("fr","B2","projet","Une réunion de projet",[
 ("Le délai est très court. Que proposez-vous ?","Sugira reduzir o escopo.",["Je propose de réduire le périmètre du projet.","Nous pourrions réduire le périmètre du projet."]),
 ("Mais le client veut toutes les fonctionnalités.","Sugira priorizar as funcionalidades essenciais.",["Il faudrait donner la priorité aux fonctionnalités essentielles.","Nous devrions prioriser les fonctionnalités essentielles."]),
 ("Comment éviter ce problème la prochaine fois ?","Diga que um planejamento melhor teria evitado o problema.",["Une meilleure planification aurait évité ce problème.","Si nous avions mieux planifié, nous aurions évité ce problème."])]),
("fr","C1","negociation","Une négociation",[
 ("Notre offre est définitive. Qu’en pensez-vous ?","Reconheça a proposta, mas manifeste reservas.",["Je comprends votre offre, mais j’ai quelques réserves.","Je comprends votre proposition, toutefois j’ai quelques réserves."]),
 ("Quel aspect vous pose problème ?","Explique que o prazo parece difícil de cumprir.",["Il me semble que le délai sera difficile à respecter.","Le délai me paraît difficile à respecter."]),
 ("Peut-on trouver un compromis ?","Sugira rever o cronograma antes de se comprometer.",["Je suggère de revoir le calendrier avant de nous engager.","Il serait préférable de revoir le calendrier avant de nous engager."])]),
("fr","C2","debate","Un débat nuancé",[
 ("Cette mesure a donc échoué, n’est-ce pas ?","Diga que seria reducionista chegar a essa conclusão.",["Il serait réducteur d’en tirer cette conclusion.","Il serait réducteur de parvenir à cette conclusion."]),
 ("Les données ne sont pourtant pas encourageantes.","Reconheça isso, mas diga que ainda não permitem decidir.",["Certes, mais les données ne permettent pas encore de trancher.","C’est vrai, mais les données ne permettent pas encore de trancher."]),
 ("Que recommandez-vous, alors ?","Sugira avaliar efeitos a longo prazo antes de concluir.",["Je recommande d’évaluer les effets à long terme avant de conclure.","Il conviendrait d’évaluer les effets à long terme avant de conclure."])]),
("en","A1","coffee","At a coffee shop",[
 ("Hi! What can I get you?","Peça um café.",["I'd like a coffee, please.","A coffee, please."]),
 ("Would you like milk with that?","Diga que quer sem leite.",["No milk, please.","Without milk, please."]),
 ("Cash or card?","Diga que vai pagar com cartão.",["By card, please.","I'll pay by card."])]),
("en","A2","train","A train ticket",[
 ("Where are you travelling to?","Diga que vai a Londres.",["I'm going to London.","I'm travelling to London."]),
 ("Single or return?","Peça ida e volta.",["A return ticket, please.","I'd like a return ticket."]),
 ("The train leaves at nine. Is that okay?","Confirme e pergunte a plataforma.",["Yes, which platform does it leave from?","Yes, what platform does the train leave from?"])]),
("en","B1","design","A job interview",[
 ("Tell me about your experience.","Diga que trabalha com design há cinco anos.",["I've worked in design for five years.","I've been working in design for five years."]),
 ("What kind of projects do you work on?","Diga que cria websites e interfaces.",["I design websites and interfaces.","I create websites and interfaces."]),
 ("Why do you want to join our team?","Diga que quer aprender e colaborar com os outros.",["I want to learn and work with others.","I'd like to learn and collaborate with others."])]),
("en","B2","project","A project meeting",[
 ("We have very little time. What do you suggest?","Sugira reduzir o escopo.",["I suggest reducing the scope of the project.","We could reduce the scope of the project."]),
 ("But the client wants every feature.","Sugira priorizar as funcionalidades essenciais.",["We should prioritise the essential features.","We should prioritize the essential features."]),
 ("How could we avoid this next time?","Diga que o planejamento melhor teria evitado o problema.",["Better planning would have avoided this problem.","If we had planned better, we would have avoided this problem."])]),
("en","C1","negotiation","A negotiation",[
 ("This is our final offer. What do you think?","Reconheça a proposta, mas manifeste reservas.",["I understand your offer, but I have some reservations.","I appreciate the offer, but I have a few reservations."]),
 ("What concerns you most?","Explique que o prazo parece difícil de cumprir.",["The deadline appears to be difficult to meet.","It seems difficult to meet the deadline."]),
 ("Can we reach a compromise?","Sugira rever o cronograma antes de se comprometer.",["I suggest reviewing the schedule before we commit.","It might be worth reviewing the schedule before we commit."])]),
("en","C2","debate","A nuanced debate",[
 ("So the policy has failed, hasn't it?","Diga que seria reducionista chegar a essa conclusão.",["It would be reductive to draw that conclusion.","It would be an oversimplification to draw that conclusion."]),
 ("The figures are hardly encouraging, though.","Reconheça isso, mas diga que ainda não permitem decidir.",["Granted, but the figures do not yet allow us to reach a conclusion.","True, but the evidence is not yet conclusive."]),
 ("What would you recommend, then?","Sugira avaliar efeitos a longo prazo antes de concluir.",["I would recommend evaluating the long-term effects before drawing a conclusion.","We should assess the long-term effects before reaching a conclusion."])]),
]
