"""Manuel de l'éditeur de donjon : génère editeur-de-donjon.html, copie les captures de l'auto-test
dans img/, puis imprime le PDF avec Edge headless.

Usage (depuis la racine du dépôt) :  python docs/manuel/build.py
Les captures manquantes sont remplacées par un schéma SVG.
"""
import glob
import html
import io
import os
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
SHOTS = os.path.join(ROOT, 'run', 'selftest', 'selftest-shots')
IMG = os.path.join(HERE, 'img')
HTML = os.path.join(HERE, 'editeur-de-donjon.html')
PDF = os.path.join(HERE, 'Editeur-de-donjon.pdf')
EDGE = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
NAMES = ['editeur-normal', 'mode-donjon', 'fenetre-marqueur', 'marqueur-pose', 'question-modifications',
         'piece-changee', 'enregistre', 'retour-normal']
VERSION = '3.0.0-alpha.1'
AB_VERSION = '0.2.0'


def e(s):
    return html.escape(str(s if s is not None else ''), quote=False)


# --------------------------------------------------------------------------- captures

def copy_shots():
    os.makedirs(IMG, exist_ok=True)
    found, missing = [], []
    for name in NAMES:
        files = glob.glob(os.path.join(SHOTS, '*-%s.png' % name))
        if files:
            shutil.copyfile(max(files, key=os.path.getmtime), os.path.join(IMG, name + '.png'))
            found.append(name)
        elif os.path.exists(os.path.join(IMG, name + '.png')):
            found.append(name)
        else:
            missing.append(name)
    return found, missing


# --------------------------------------------------------------------------- schémas SVG

def screen_svg(bar=True, question=False, tools=True, marker=False, note=''):
    """Schéma d'écran : menu, barre d'outils, barre du mode, éventuellement la question et la fenêtre Marqueur."""
    p = ['<svg viewBox="0 0 640 360" xmlns="http://www.w3.org/2000/svg" font-family="Segoe UI, Arial, sans-serif">',
         '<rect x="1" y="1" width="638" height="358" rx="8" fill="#20242e" stroke="#9aa6bd"/>',
         '<rect x="1" y="1" width="638" height="18" rx="8" fill="#2c3342"/>',
         '<text x="12" y="14" font-size="10" fill="#cfd8ea">ArcadiaBuild   Éditeur   Édition   Sélection   Fenêtre</text>']
    y = 22
    if tools:
        p.append('<rect x="6" y="%d" width="628" height="22" rx="4" fill="#2c3342"/>' % y)
        p.append('<text x="14" y="%d" font-size="10" fill="#cfd8ea">Barre d\'outils : profil « Éditeur de donjon »</text>' % (y + 14))
        y += 26
    if bar:
        p.append('<rect x="6" y="%d" width="628" height="22" rx="4" fill="#2f5fd0"/>' % y)
        p.append('<text x="14" y="%d" font-size="10" fill="#fff" font-weight="bold">Éditeur de donjon</text>' % (y + 14))
        p.append('<text x="112" y="%d" font-size="10" fill="#fff">Kit ▾   Pièce ▾   v2   Enregistrée   [Enregistrer] [Fermer]</text>' % (y + 14))
        y += 26
    if question:
        p.append('<rect x="6" y="%d" width="628" height="22" rx="4" fill="#fff5e3" stroke="#f5a623"/>' % y)
        p.append('<text x="14" y="%d" font-size="10" fill="#4a3a14">La pièce a des modifications non enregistrées. Avant de changer de pièce :  [Enregistrer] [Abandonner] [Annuler]</text>' % (y + 14))
        y += 26
    p.append('<rect x="6" y="%d" width="628" height="%d" rx="4" fill="#3a4152"/>' % (y, 354 - y))
    p.append('<text x="320" y="%d" font-size="12" fill="#9aa6bd" text-anchor="middle">Vue du monde : la pièce dans l\'atelier</text>' % (y + 90))
    if marker:
        p.append('<rect x="30" y="%d" width="180" height="120" rx="5" fill="#20242e" stroke="#9aa6bd"/>' % (y + 20))
        p.append('<text x="40" y="%d" font-size="10" fill="#fff">Marqueur</text>' % (y + 36))
        p.append('<text x="40" y="%d" font-size="9" fill="#cfd8ea">Type · Identifiant · Orientation</text>' % (y + 54))
        p.append('<text x="40" y="%d" font-size="9" fill="#cfd8ea">Paramètres · Marqueur valide</text>' % (y + 70))
    if note:
        p.append('<text x="320" y="%d" font-size="11" fill="#cfd8ea" text-anchor="middle">%s</text>' % (y + 112, e(note)))
    p.append('</svg>')
    return ''.join(p)


FALLBACK = {
    'editeur-normal': lambda: screen_svg(bar=False, tools=True, note='Éditeur ArcadiaBuild en mode Normal : pas de barre du mode'),
    'mode-donjon': lambda: screen_svg(bar=True, tools=True, marker=False),
    'fenetre-marqueur': lambda: screen_svg(bar=True, tools=True, marker=True, note='Outil Marqueur actif : la fenêtre Marqueur au bord droit'),
    'marqueur-pose': lambda: screen_svg(bar=True, tools=True, marker=True, note='Un marqueur posé, avec son cadre et son étiquette'),
    'question-modifications': lambda: screen_svg(bar=True, question=True, tools=True),
    'piece-changee': lambda: screen_svg(bar=True, tools=True, note='Une autre pièce est ouverte à la place'),
    'enregistre': lambda: screen_svg(bar=True, tools=True, note='Enregistrée : « Pièce enregistrée, kit rechargé »'),
    'retour-normal': lambda: screen_svg(bar=False, tools=True, note='De retour en mode Normal, profil de barre d\'outils précédent'),
}

DOOR_SVG = """
<svg viewBox="0 0 560 330" xmlns="http://www.w3.org/2000/svg" font-family="Segoe UI, Arial, sans-serif">
<rect x="0" y="0" width="560" height="330" fill="#fff"/>
<rect x="60" y="20" width="384" height="288" fill="#d9dde6" stroke="#55607a"/>
<rect x="180" y="68" width="144" height="120" fill="#fff" stroke="#2f9e62" stroke-width="3"/>
<rect x="60" y="188" width="384" height="24" fill="#8b93a6"/>
<text x="252" y="132" font-size="13" fill="#2f9e62" text-anchor="middle" font-weight="bold">Ouverture</text>
<text x="252" y="150" font-size="11" fill="#2f9e62" text-anchor="middle">6 de large, 5 de haut</text>
<text x="252" y="204" font-size="11" fill="#fff" text-anchor="middle">sol : y = 4</text>
<line x1="180" y1="300" x2="180" y2="318" stroke="#55607a"/><line x1="324" y1="300" x2="324" y2="318" stroke="#55607a"/>
<text x="252" y="326" font-size="11" fill="#55607a" text-anchor="middle">blocs 5 à 10 le long du mur</text>
<text x="60" y="296" font-size="10" fill="#55607a" text-anchor="middle">0</text>
<text x="444" y="296" font-size="10" fill="#55607a" text-anchor="middle">16</text>
<line x1="460" y1="68" x2="460" y2="188" stroke="#55607a"/><line x1="455" y1="68" x2="465" y2="68" stroke="#55607a"/><line x1="455" y1="188" x2="465" y2="188" stroke="#55607a"/>
<text x="470" y="132" font-size="11" fill="#55607a">y = 5 à 9</text>
<text x="470" y="146" font-size="11" fill="#55607a">(5 blocs)</text>
<line x1="40" y1="308" x2="40" y2="20" stroke="#aab3c5" stroke-dasharray="3 3"/>
<text x="36" y="26" font-size="10" fill="#55607a" text-anchor="end">haut</text>
<text x="36" y="308" font-size="10" fill="#55607a" text-anchor="end">y = 0</text>
</svg>"""

FLOW_SVG = """
<svg viewBox="0 0 620 230" xmlns="http://www.w3.org/2000/svg" font-family="Segoe UI, Arial, sans-serif">
<defs><marker id="a" markerWidth="8" markerHeight="8" refX="7" refY="4" orient="auto"><path d="M0,0 L8,4 L0,8 z" fill="#55607a"/></marker></defs>
<rect width="620" height="230" fill="#fff"/>
<rect x="10" y="85" width="130" height="50" rx="8" fill="#2f5fd0"/>
<text x="75" y="107" font-size="12" fill="#fff" text-anchor="middle">Changer de pièce</text><text x="75" y="123" font-size="10" fill="#dbe5ff" text-anchor="middle">ou fermer</text>
<polygon points="250,70 330,110 250,150 170,110" fill="#fff5e3" stroke="#f5a623" stroke-width="2"/>
<text x="250" y="106" font-size="11" fill="#4a3a14" text-anchor="middle">Modifications</text><text x="250" y="121" font-size="11" fill="#4a3a14" text-anchor="middle">non enregistrées ?</text>
<line x1="140" y1="110" x2="170" y2="110" stroke="#55607a" stroke-width="2" marker-end="url(#a)"/>
<rect x="440" y="10" width="170" height="44" rx="8" fill="#edf8f1" stroke="#2f9e62"/>
<text x="525" y="30" font-size="12" fill="#1d5a39" text-anchor="middle" font-weight="bold">Enregistrer</text><text x="525" y="45" font-size="10" fill="#1d5a39" text-anchor="middle">enregistre, puis continue</text>
<rect x="440" y="93" width="170" height="44" rx="8" fill="#fdeeee" stroke="#d64545"/>
<text x="525" y="113" font-size="12" fill="#7a1f1f" text-anchor="middle" font-weight="bold">Abandonner</text><text x="525" y="128" font-size="10" fill="#7a1f1f" text-anchor="middle">perd les modifications, continue</text>
<rect x="440" y="176" width="170" height="44" rx="8" fill="#f3f6fc" stroke="#2f5fd0"/>
<text x="525" y="196" font-size="12" fill="#162c70" text-anchor="middle" font-weight="bold">Annuler</text><text x="525" y="211" font-size="10" fill="#162c70" text-anchor="middle">rien ne change</text>
<line x1="330" y1="110" x2="360" y2="110" stroke="#55607a" stroke-width="2"/><text x="345" y="100" font-size="10" fill="#55607a" text-anchor="middle">oui</text>
<line x1="360" y1="32" x2="360" y2="198" stroke="#55607a" stroke-width="2"/>
<line x1="360" y1="32" x2="440" y2="32" stroke="#55607a" stroke-width="2" marker-end="url(#a)"/>
<line x1="360" y1="115" x2="440" y2="115" stroke="#55607a" stroke-width="2" marker-end="url(#a)"/>
<line x1="360" y1="198" x2="440" y2="198" stroke="#55607a" stroke-width="2" marker-end="url(#a)"/>
<text x="250" y="190" font-size="10" fill="#55607a" text-anchor="middle">non : l'action se fait aussitôt</text>
<line x1="250" y1="150" x2="250" y2="172" stroke="#55607a" stroke-width="2" marker-end="url(#a)"/>
<text x="250" y="212" font-size="11" fill="#162c70" text-anchor="middle">(pas de question)</text>
</svg>"""


def fig(name, caption, found, half=False):
    if name in found:
        inner = '<img src="img/%s.png" alt="%s">' % (name, e(caption))
    else:
        inner = FALLBACK[name]()
    return '<figure%s>%s<figcaption>%s</figcaption></figure>' % (' class="half"' if half else '', inner, caption)


# --------------------------------------------------------------------------- données des marqueurs
# Transcrit de core/.../kit/marker/MarkerType.java et ParamSpec.java.
# param : (nom, libellé de la fenêtre, type, bornes, défaut, effet)
S = 'durée (s)'
MARKERS = [
    ('mob_spawn', 'Apparition de mob', 'point', 'aucune',
     'Point d\'apparition des mobs de la salle. Remplace les points <code>wave_spawns</code> : une pièce qui en a est une salle de combat.',
     [('group', 'Type de mob', 'identifiant', 'namespace:chemin', 'aucun', 'Type de mob imposé à ce point (sinon celui tiré pour la salle).'),
      ('weight', 'Poids', 'entier', '1 à 100', '1', 'Répète le point : le i-ème mob va au i-ème point de la liste ainsi répétée (a de poids 1, b de poids 2 : a, b, b, a…).')],
     'Visé par un <code>wave_trigger</code>.'),
    ('boss_spawn', 'Apparition du boss', 'point', 'aucune',
     'Point d\'apparition du boss. Remplace <code>boss_spawns</code>. N\'est permis que dans une salle de boss.',
     [], 'Aucun lien.'),
    ('chest', 'Coffre', 'point', 'horizontale, facultative',
     'Le coffre de la structure est vidé puis rempli au début de la partie (tirage selon la seed et la position). Sans coffre à cet endroit, un coffre est posé.',
     [('loot_table', 'Table de butin', 'identifiant', 'namespace:chemin', 'aucun', 'Table de butin tirée. Il faut <code>loot_table</code> <em>ou</em> <code>items</code>, jamais les deux ni aucun.'),
      ('items', 'Objets (id*nombre, ...)', 'liste d\'objets', '1 à 27 objets, nombre de 1 à 64', 'aucun', 'Contenu fixe. Dans la fenêtre : <code>minecraft:bread*3, minecraft:emerald</code>.')],
     'Aucun lien.'),
    ('rest_point', 'Point de repos', 'point', 'aucune',
     'À chaque battement, soigne les joueurs à moins de <code>radius</code> blocs.',
     [('radius', 'Rayon', 'nombre', '1 à 16', '4', 'Distance de soin, en blocs.'),
      ('heal', 'Soin (PV)', 'nombre', '0 à 40', '2', 'Points de vie rendus à chaque battement.'),
      ('interval_seconds', 'Intervalle (s)', S, '0,25 à 3 600', '2', 'Temps entre deux battements.'),
      ('safe', 'Zone sûre', 'case', 'oui / non', 'oui', 'Repousse les mobs de la partie qui s\'approchent.')],
     'Aucun lien.'),
    ('arrow_trap', 'Piège à flèches', 'point', 'obligatoire',
     'Tire une vraie flèche depuis le bloc du marqueur (un distributeur dans le mur, par exemple), non ramassable. Ses flèches sont retirées en fin de partie.',
     [('trigger', 'Déclenchement', 'choix', 'cyclic, linked', 'cyclic', '<code>cyclic</code> : tous les <code>interval_seconds</code>. <code>linked</code> : par une zone de déclenchement qui le vise.'),
      ('interval_seconds', 'Intervalle (s)', S, '0,25 à 3 600', '2', 'Temps entre deux tirs. Inutile (donc refusé) avec <code>linked</code>.'),
      ('damage', 'Dégâts', 'nombre', '0,5 à 40', '4', 'Dégâts de la flèche.'),
      ('speed', 'Vitesse', 'nombre', '0,5 à 4', '1,6', 'Vitesse de la flèche.')],
     'Peut être visé par une <code>trigger_zone</code> (obligatoire s\'il est <code>linked</code>).'),
    ('spike_trap', 'Piège à pointes', 'point ou zone', 'aucune',
     'La zone est celle où se tiennent les pieds des joueurs (le bloc au-dessus du sol). Blesse ceux qui y sont au moment du coup ; un déclic prévient pendant le délai.',
     [('trigger', 'Déclenchement', 'choix', 'step, cyclic, linked', 'step', '<code>step</code> : un joueur met le pied dans la zone. <code>cyclic</code> : en permanence. <code>linked</code> : par une zone de déclenchement.'),
      ('damage', 'Dégâts', 'nombre', '0,5 à 40', '6', 'Dégâts infligés.'),
      ('delay_seconds', 'Délai (s)', S, '0 à 10', '0,5', 'Entre le déclic et le coup.'),
      ('interval_seconds', 'Intervalle (s)', S, '0,25 à 3 600', '3', 'Réarmement. Inutile (refusé) avec <code>linked</code>.')],
     'Peut être visé par une <code>trigger_zone</code> (obligatoire s\'il est <code>linked</code>).'),
    ('fire_jet', 'Jet de flammes', 'point', 'obligatoire',
     'Flammes sur <code>length</code> blocs devant le marqueur pendant <code>duration_seconds</code> : met en feu et blesse.',
     [('trigger', 'Déclenchement', 'choix', 'cyclic, linked', 'cyclic', '<code>cyclic</code> : périodique. <code>linked</code> : par une zone de déclenchement.'),
      ('duration_seconds', 'Durée (s)', S, '0,25 à 10', '1,5', 'Durée des flammes.'),
      ('interval_seconds', 'Intervalle (s)', S, '0,25 à 3 600', '4', 'Temps entre deux jets. Inutile (refusé) avec <code>linked</code>.'),
      ('length', 'Longueur', 'entier', '1 à 8', '3', 'Longueur du jet, en blocs.'),
      ('damage', 'Dégâts', 'nombre', '0 à 40', '2', 'Dégâts infligés.')],
     'Peut être visé par une <code>trigger_zone</code> (obligatoire s\'il est <code>linked</code>).'),
    ('pit', 'Fosse', 'point ou zone', 'aucune',
     'La zone est le sol qui s\'effondre quand un joueur s\'y tient ; le kit construit le fond de la fosse dessous, dans la pièce. Le sol revient après <code>restore_seconds</code>, jamais sur un joueur. Volume limité à 1 024 blocs.',
     [('trigger', 'Déclenchement', 'choix', 'step, linked', 'step', '<code>step</code> : un joueur s\'y tient. <code>linked</code> : par une zone de déclenchement.'),
      ('delay_seconds', 'Délai (s)', S, '0 à 10', '1', 'Entre le déclenchement et l\'effondrement.'),
      ('restore_seconds', 'Retour après (s, 0 : jamais)', S, '0 à 3 600', '10', 'Le sol revient après ce délai ; 0 : jamais.')],
     'Peut être visé par une <code>trigger_zone</code> (obligatoire s\'il est <code>linked</code>).'),
    ('hidden_door', 'Porte secrète', 'point ou zone', 'aucune',
     'Les blocs de la zone, mémorisés au début, disparaissent couche par couche depuis le haut avec un son à chaque couche, puis réapparaissent depuis le bas. Une couche ne se referme jamais sur un joueur : elle attend. Volume limité à 1 024 blocs.',
     [('layer_seconds', 'Par couche (s)', S, '0,05 à 5', '0,25', 'Durée d\'une couche.'),
      ('close_after_seconds', 'Fermeture après (s, 0 : reste ouverte)', S, '0 à 3 600', '0', '0 : la porte reste ouverte.'),
      ('sound', 'Son', 'identifiant', 'namespace:chemin', 'minecraft:block.piston.contract', 'Son joué à chaque couche.')],
     'Aucun lien sortant. Visée par un levier ou une zone de déclenchement.'),
    ('lever', 'Levier', 'point', 'facultative (toutes les faces)',
     'Un levier vanilla réel, à poser dans la structure ; sinon il est posé, orienté par <code>facing</code> (horizontale : sur un mur ; <code>up</code> : au sol ; <code>down</code> : au plafond). Abaissé, il ouvre ses portes ; relevé, il les referme. En mode aventure, le clic sur un levier marqué est autorisé.',
     [], 'Vise au moins une <code>hidden_door</code>.'),
    ('trigger_zone', 'Zone de déclenchement', 'point ou zone', 'aucune',
     'Un joueur qui a les pieds dans la zone déclenche ses liens : ouvre les portes, arme les pièges, lance les vagues. Une plaque de pression de la structure n\'est qu\'un décor : c\'est la zone qui compte.',
     [('once', 'Une seule fois', 'case', 'oui / non', 'oui', 'Ne se déclenche qu\'une fois.'),
      ('cooldown_seconds', 'Recharge (s)', S, '0,25 à 3 600', '2', 'Délai avant un nouveau déclenchement. Inutile (refusé) avec <code>once</code> coché.')],
     'Vise au moins un lien : <code>hidden_door</code>, piège <code>linked</code>, <code>wave_trigger</code>.'),
    ('wave_trigger', 'Déclencheur de vague', 'point', 'aucune',
     'Une seule vague par partie. Ses mobs sont suivis et retirés en fin de partie comme les renforts du boss, sans compter dans la salle.',
     [('group', 'Type de mob', 'identifiant', 'namespace:chemin', 'aucun', 'Type de mob de la vague (sinon celui tiré pour la salle).'),
      ('count', 'Nombre', 'entier', '1 à 20', '3', 'Nombre de mobs de la vague.')],
     'Vise des <code>mob_spawn</code> (sinon la vague apparaît à son propre point). Doit être visé par une <code>trigger_zone</code>.'),
]

FAMILY = {'mob_spawn': ('Apparition', '#ff5a5a'), 'boss_spawn': ('Apparition', '#ff5a5a'),
          'chest': ('Butin et repos', '#ffc447'), 'rest_point': ('Butin et repos', '#ffc447'),
          'arrow_trap': ('Piège', '#ff8a2a'), 'spike_trap': ('Piège', '#ff8a2a'),
          'fire_jet': ('Piège', '#ff8a2a'), 'pit': ('Piège', '#ff8a2a'),
          'hidden_door': ('Passage', '#4cc3ff'), 'lever': ('Passage', '#4cc3ff'),
          'trigger_zone': ('Passage', '#4cc3ff'), 'wave_trigger': ('Vague', '#c77dff')}


def marker_sheets():
    out = []
    for tid, label, shape, facing, effect, params, links in MARKERS:
        fam, col = FAMILY[tid]
        h = ['<div class="mk" style="--m:%s"><div class="mkh"><span class="dot"></span><code class="tid">%s</code>'
             '<span class="mkn">%s</span><span class="fam">%s</span></div>' % (col, tid, e(label), fam)]
        h.append('<p>%s</p>' % effect)
        h.append('<table class="meta"><tr><td class="t">Forme</td><td>%s</td><td class="t">Orientation</td><td>%s</td></tr>'
                 '<tr><td class="t">Liens</td><td colspan="3">%s</td></tr></table>' % (shape, facing, links))
        if params:
            rows = ''.join('<tr><td class="t"><code>%s</code><br><span class="small">%s</span></td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>'
                           % (n, e(lab), t, b, '<code>%s</code>' % d if d != 'aucun' else 'aucun', ef)
                           for n, lab, t, b, d, ef in params)
            h.append('<table class="ref"><thead><tr><th>Paramètre</th><th>Type</th><th>Bornes</th><th>Défaut</th><th>Effet</th></tr></thead><tbody>%s</tbody></table>' % rows)
        else:
            h.append('<p class="small">Aucun paramètre.</p>')
        h.append('</div>')
        out.append(''.join(h))
    return ''.join(out)


ANSWERS = [
    ('opened', 'Pièce ouverte dans l\'atelier', 'L\'ouverture a réussi.'),
    ('closed', 'Pièce fermée', 'La session est fermée, l\'atelier libéré, le joueur est revenu à son point de retour.'),
    ('updated', 'Modifié', 'Une action sur un marqueur ou un lien a été appliquée (pose, changement, déplacement, retrait, lien) ou le changement de pièce a eu lieu.'),
    ('saved', 'Pièce enregistrée, kit rechargé', 'L\'enregistrement est fait : le datapack est écrit et le kit remplacé dans le serveur.'),
    ('not_allowed', 'Réservé aux opérateurs', 'Le joueur n\'est pas opérateur (niveau 2). Voir le dépannage.'),
    ('rate_limited', 'Trop rapide, réessayer', 'Actions trop rapprochées : 2 ticks entre deux actions, 20 pour ouvrir, enregistrer ou fermer.'),
    ('no_session', 'Aucune pièce ouverte', 'L\'action demande une pièce ouverte et il n\'y en a pas.'),
    ('already_editing', 'Une pièce est déjà ouverte par vous', 'Une seule session par joueur : changer de pièce depuis la barre, ou fermer d\'abord.'),
    ('piece_busy', 'Cette pièce est déjà en cours d\'édition', 'Une seule session par pièce : un autre opérateur l\'a ouverte.'),
    ('workshop_full', 'L\'atelier est plein', 'Les 16 sessions possibles sont prises.'),
    ('unknown_kit', 'Kit inconnu', 'Le kit demandé n\'est pas chargé (absent ou invalide : voir le journal du serveur).'),
    ('unknown_piece', 'Pièce inconnue', 'Le kit n\'a pas de pièce de cet identifiant.'),
    ('no_structure', 'Structure absente ou de mauvaise taille', 'Le fichier de structure de la pièce manque, ou ses dimensions ne correspondent pas à sa taille en cellules.'),
    ('no_dimension', 'La dimension des donjons n\'est pas chargée', 'L\'atelier est dans cette dimension ; sans elle, l\'ouverture est refusée.'),
    ('bad_request', 'Demande invalide', 'La demande reçue est incomplète ou hors bornes.'),
    ('outside', 'Hors de la pièce', 'La position visée est en dehors de la pièce.'),
    ('invalid_marker', 'Marqueur refusé', 'Le marqueur ne respecte pas les règles de validation ; la raison suit après les deux-points.'),
    ('unknown_marker', 'Marqueur inconnu', 'Aucun marqueur de cet identifiant dans la pièce.'),
    ('too_many_markers', 'Trop de marqueurs dans cette pièce', 'La limite est de 128 marqueurs par pièce.'),
    ('link_refused', 'Lien refusé', 'Aucun des deux sens n\'est permis entre ces deux types, ou le lien viserait le marqueur lui-même.'),
    ('save_refused', 'Enregistrement refusé', 'Un marqueur est invalide, le kit obtenu ne se relit pas, ou une porte est bouchée ; les raisons s\'affichent.'),
    ('save_failed', 'Écriture impossible', 'Le datapack n\'a pas pu être écrit sur le disque du serveur.'),
    ('unsaved', 'Modifications non enregistrées : enregistrer ou abandonner d\'abord', 'Le changement de pièce ou la fermeture a été demandé sans régler les modifications (la barre pose la question).'),
]


def answers_table():
    rows = ''.join('<tr><td class="t"><code>%s</code></td><td>%s</td><td>%s</td></tr>' % (k.upper(), e(m), s) for k, m, s in ANSWERS)
    return ('<table class="ref"><thead><tr><th>Réponse</th><th>Message affiché</th><th>Sens</th></tr></thead><tbody>%s</tbody></table>' % rows)


# --------------------------------------------------------------------------- chapitres

def chapters(found):
    C = []

    C.append((1, 'var(--blue)', 'Installation', 'Les deux mods, les droits.', """
<p>L'éditeur de donjon est la partie d'<strong>Arcadia Dungeon</strong> qui permet d'ouvrir une pièce d'un kit dans un atelier, de la modifier, d'y poser des marqueurs (apparitions, coffres, pièges, passages) puis de l'enregistrer. Il s'utilise <em>dans</em> l'éditeur d'ArcadiaBuild : ce manuel ne couvre que le mode « Éditeur de donjon ».</p>
<h2>Ce qu'il faut</h2>
<table class="ref"><thead><tr><th>Mod</th><th>Version</th><th>Rôle</th></tr></thead><tbody>
<tr><td class="t">Arcadia Dungeon</td><td>%(v)s</td><td>Le jeu de donjon, les kits et le serveur de l'éditeur.</td></tr>
<tr><td class="t">ArcadiaBuild</td><td>%(ab)s ou plus récent</td><td>Facultatif pour jouer, <strong>requis pour l'éditeur</strong> : il fournit la fenêtre, la barre d'outils, les outils de construction et les surimpressions.</td></tr>
</tbody></table>
<ol class="steps">
<li>Copiez les jars des deux mods dans le dossier <code>mods</code> du <strong>serveur</strong>.</li>
<li>Copiez les mêmes jars dans le dossier <code>mods</code> du <strong>client de chaque bâtisseur</strong>.</li>
<li>Lancez le jeu. Sans ArcadiaBuild, Arcadia Dungeon marche comme avant, mais le menu du mode n'existe pas (voir le chapitre 13).</li>
</ol>
<h2>Droits</h2>
<p>Le serveur vérifie les droits à chaque action. Il faut :</p>
<ul>
<li>être <strong>opérateur de niveau 2</strong> ;</li>
<li>avoir les nœuds de permission d'ArcadiaBuild : <code>arcadiabuild.use</code> et <code>arcadiabuild.tool.arcadia_dungeon.editor_marker</code>, <code>editor_link</code>, <code>editor_remove</code>, <code>editor_move</code>, <code>editor_session</code> (même préfixe <code>arcadiabuild.tool.arcadia_dungeon.</code>).</li>
</ul>
<div class="note"><b>Bon à savoir.</b> Ces nœuds sont accordés par défaut au niveau d'opérateur 2. Il n'y a rien à configurer tant que vous n'utilisez pas un mod de permissions.</div>
""" % {'v': VERSION, 'ab': AB_VERSION}))

    C.append((2, 'var(--green)', 'Entrer et sortir du mode', 'Le menu Éditeur &gt; Mode.', """
<p>On entre dans l'éditeur d'ArcadiaBuild avec la touche accent grave <kbd>`</kbd>, puis on choisit le mode dans le menu <strong>Éditeur &gt; Mode</strong>.</p>
%(f1)s
<h2>Entrer</h2>
<ol class="steps">
<li>Ouvrez l'éditeur d'ArcadiaBuild avec <kbd>`</kbd>.</li>
<li>Menu <strong>Éditeur &gt; Mode</strong> : deux entrées, <strong>Normal</strong> et <strong>Éditeur de donjon</strong> (cochée quand le mode est actif). Choisissez « Éditeur de donjon ».</li>
<li>Si aucune pièce n'est ouverte, l'atelier s'ouvre sur <strong>la dernière pièce éditée</strong> (mémorisée dans <code>config/arcadia_dungeon-editor.properties</code>), sinon sur la <strong>première pièce du kit par défaut</strong> <code>arcadia_dungeon:test</code>.</li>
<li>Le joueur est téléporté dans l'atelier (la dimension des donjons). <strong>L'éditeur se rouvre de lui-même</strong> à l'arrivée.</li>
</ol>
%(f2)s
<h2>Sortir</h2>
<p>Choisissez <strong>Normal</strong> dans le menu Mode (ou décochez « Éditeur de donjon ») : c'est équivalent à <strong>Fermer</strong>. La pièce est retirée de l'atelier, les chunks sont libérés et le joueur revient à son point de retour. Si la pièce a des modifications non enregistrées, la barre pose d'abord la question (chapitre 3).</p>
%(f3)s
<div class="note"><b>Les commandes restent.</b> <code>/arcadia_dungeon editor open</code>, <code>save</code> et <code>close</code> existent toujours, mais le menu les rend inutiles.</div>
""" % {'f1': fig('editeur-normal', 'L\'éditeur d\'ArcadiaBuild en mode Normal : le menu Éditeur contient l\'entrée Mode.', found),
       'f2': fig('mode-donjon', 'Le mode « Éditeur de donjon » actif : barre du mode sous l\'en-tête, profil de barre d\'outils dédié ; la fenêtre Marqueur reste fermée tant que l’outil Marqueur n’est pas actif.', found, half=True),
       'f3': fig('retour-normal', 'Retour en mode Normal : la barre du mode a disparu et le profil de barre d\'outils précédent est revenu.', found)}))

    C.append((3, 'var(--orange)', 'Choisir une pièce', 'La barre du mode, la fenêtre Pièces du kit, l\'atelier.', """
<h2>La barre du mode</h2>
<p>Sous l'en-tête de l'éditeur, la barre est visible en permanence tant que le mode est actif. De gauche à droite :</p>
<table class="ref"><thead><tr><th>Élément</th><th>Rôle</th></tr></thead><tbody>
<tr><td class="t">Éditeur de donjon</td><td>Pastille du mode.</td></tr>
<tr><td class="t">Kit</td><td>Menu : le kit dont on liste les pièces.</td></tr>
<tr><td class="t">Pièce</td><td>Menu des pièces du kit, présentées « pièce (kind) ». Choisir une autre pièce l'ouvre à la place de celle-ci. Si on a changé de kit, l'entrée « (choisir) » est affichée d'abord.</td></tr>
<tr><td class="t">vN</td><td>Version du kit.</td></tr>
<tr><td class="t">Enregistrée / Non enregistrée</td><td>État de la pièce.</td></tr>
<tr><td class="t">Enregistrer, Fermer</td><td>Boutons (chapitre 11 pour l'enregistrement).</td></tr>
<tr><td class="t">Dernière réponse</td><td>Le dernier message du serveur (chapitre 10), avec son détail après deux-points.</td></tr>
</tbody></table>
<p>Pendant l'ouverture, la barre affiche « Ouverture de la pièce… » et un bouton « Quitter le mode ».</p>
%(f1)s
<h2>Changer de pièce avec des modifications non enregistrées</h2>
<p>Une pièce est « non enregistrée » dès que ses marqueurs <em>ou ses blocs</em> ont changé, y compris par les outils de construction d'ArcadiaBuild. Dans ce cas, changer de pièce (ou fermer) fait apparaître une ligne :</p>
<div class="note"><b>La pièce a des modifications non enregistrées. Avant de changer de pièce :</b> (ou « Avant de fermer : ») <kbd>Enregistrer</kbd> <kbd>Abandonner</kbd> <kbd>Annuler</kbd></div>
<ul>
<li><strong>Enregistrer</strong> enregistre, puis continue (« Enregistrement… » s'affiche). Si l'enregistrement est refusé, les raisons s'affichent dans la barre, la question disparaît et rien ne change.</li>
<li><strong>Abandonner</strong> perd les modifications et continue.</li>
<li><strong>Annuler</strong> ne fait rien : on reste sur la pièce.</li>
</ul>
<figure>%(flow)s<figcaption>Le flux de la question.</figcaption></figure>
%(f2)s
<h2>La fenêtre « Pièces du kit »</h2>
<p>Menu <strong>Fenêtre &gt; Outils d'ArcadiaBuild</strong> : liste les pièces des kits chargés sous la forme « kit / pièce (kind) ». Choisissez-en une et cliquez <strong>Ouvrir</strong> ; <strong>Actualiser</strong> redemande la liste au serveur. Elle est réservée aux opérateurs : « Aucune pièce reçue (réservé aux opérateurs) » s'affiche sinon. Les mêmes règles que la barre s'appliquent (question si modifications).</p>
<h2>L'atelier</h2>
<ul>
<li>La pièce est posée <strong>sans rotation</strong> dans la dimension des donjons, en <code>x = 256 × emplacement</code>, <code>y = 64</code>, <code>z = -65 536</code>. C'est loin des instances de donjon (alignées sur <code>z = 0</code>).</li>
<li>L'emplacement est d'abord vidé ; ses chunks restent chargés jusqu'à la fermeture.</li>
<li>Le joueur est mené dans l'ouverture de la première porte. Son point de retour est mémorisé.</li>
<li>Une seule session par joueur, une seule par pièce, 16 sessions au plus.</li>
<li>Il n'y a pas de repli sur le monde courant, pour ne pas écraser de terrain : sans la dimension des donjons, l'ouverture est refusée (<code>NO_DIMENSION</code>).</li>
</ul>
""" % {'f1': fig('mode-donjon', 'La barre du mode : Kit, Pièce, version, état, Enregistrer et Fermer.', found),
       'f2': fig('question-modifications', 'La question apparaît sous la barre quand la pièce a des modifications non enregistrées.', found) + fig('piece-changee', 'Après la réponse, l\'autre pièce est ouverte à la place.', found),
       'flow': FLOW_SVG}))

    C.append((4, 'var(--violet)', 'La barre d\'outils du mode', 'Le profil « Éditeur de donjon ».', """
<p>En mode donjon, la barre d'outils d'ArcadiaBuild passe automatiquement sur le profil <strong>« Éditeur de donjon »</strong>. Ce profil est <strong>temporaire</strong> : il n'est jamais enregistré. Pour en garder une copie, dupliquez-le depuis le menu de la barre d'outils. À la sortie du mode, le profil d'avant revient.</p>
%(f1)s
<table class="ref"><thead><tr><th>Groupe</th><th>Outils</th></tr></thead><tbody>
<tr><td class="t">Donjon</td><td>Marqueur, Lien, Supprimer marqueur, Déplacer</td></tr>
<tr><td class="t">Sélection</td><td>Sélection rectangulaire, Sélection magique, Baguette</td></tr>
<tr><td class="t">Construction</td><td>Dessiner, Remplissage, Peintre, Effacer, Extruder, Cloner, Déplacer, Empiler, Miroir</td></tr>
<tr><td class="t">Formes</td><td>Forme</td></tr>
<tr><td class="t">Utilitaires</td><td>Règle</td></tr>
</tbody></table>
<div class="note"><b>Deux outils « Déplacer ».</b> Celui du groupe Donjon déplace un <em>marqueur</em>. Celui du groupe Construction est l'outil d'ArcadiaBuild, qui déplace des <em>blocs</em>.</div>
""" % {'f1': fig('mode-donjon', 'Le profil de barre d\'outils « Éditeur de donjon », à gauche.', found)}))

    C.append((5, 'var(--teal)', 'Les outils', 'Poser, relier, supprimer, déplacer.', """
<p>Les quatre outils du groupe Donjon ne font que viser et envoyer : le serveur applique, valide et renvoie l'état. Hors session, ils ne font rien. Chaque outil affiche une courte consigne dans ses options.</p>
<h2>Marqueur</h2>
<p>Un clic pose le marqueur dont le type et les paramètres sont réglés dans la fenêtre Marqueur (chapitre 6).</p>
<table class="ref"><thead><tr><th>Option</th><th>Effet</th></tr></thead><tbody>
<tr><td class="t">Type</td><td>Le type de marqueur à poser (la même liste que dans la fenêtre Marqueur).</td></tr>
<tr><td class="t">Utiliser la sélection (types à zone)</td><td>Un type à zone prend la sélection d'ArcadiaBuild si elle existe, comme zone du marqueur.</td></tr>
<tr><td class="t">Devant la face cliquée</td><td>Coché : le marqueur est posé dans le bloc adjacent à la face cliquée. Décoché : sur le bloc cliqué.</td></tr>
</tbody></table>
<ul>
<li>L'orientation « auto » prend la face cliquée.</li>
<li>Un identifiant vide donne <code>&lt;type&gt;_&lt;n&gt;</code> (premier numéro libre dans la pièce). Un identifiant saisi ne sert qu'une fois : le clic suivant en tire un nouveau.</li>
<li>Le marqueur posé devient le marqueur choisi.</li>
</ul>
%(f1)s
<h2>Lien</h2>
<p>Clic sur le marqueur <strong>A</strong> (celui qui déclenche : levier, zone, vague), puis sur <strong>B</strong> (sa cible). Si seul B &rarr; A est permis (une porte, puis son levier), le lien est posé dans ce sens. Un lien qui existe déjà est <strong>retiré</strong>. <kbd>Échap</kbd> annule le premier clic. Voir le chapitre 8.</p>
<h2>Supprimer marqueur</h2>
<p>Un clic retire le marqueur visé <strong>et les liens vers lui</strong>.</p>
<h2>Déplacer</h2>
<p>Clic sur le marqueur, puis sur sa nouvelle place (le coin minimal du marqueur va sur le bloc adjacent à la face cliquée). La taille ne change pas. <kbd>Échap</kbd> annule.</p>
<h2>Les outils de construction utiles</h2>
<p>Tous les outils de construction d'ArcadiaBuild restent permis pour modifier les blocs de la pièce. Les plus utiles ici :</p>
<ul>
<li><strong>Sélection rectangulaire</strong> : sélectionner une zone, puis poser un marqueur de zone (porte secrète, zone de déclenchement, fosse) avec « Utiliser la sélection ».</li>
<li><strong>Dessiner</strong>, <strong>Remplissage</strong>, <strong>Effacer</strong> : bâtir ou creuser.</li>
<li><strong>Cloner</strong>, <strong>Empiler</strong>, <strong>Miroir</strong> : répéter un motif.</li>
<li><strong>Règle</strong> : vérifier les distances (ouverture des portes, par exemple).</li>
</ul>
<p>Leur fonctionnement complet est dans le guide d'ArcadiaBuild.</p>
""" % {'f1': fig('marqueur-pose', 'Un marqueur posé : cadre coloré et étiquette « type : id [orientation] ».', found)}))

    C.append((6, 'var(--pink)', 'La fenêtre Marqueur', 'Régler le marqueur à poser.', """
<p>La fenêtre <strong>Marqueur</strong> est fermée à l'entrée du mode. Elle <strong>s'ouvre d'elle-même</strong> quand l'outil Marqueur devient actif ou qu'un marqueur est choisi, et <strong>se ferme</strong> quand on passe à un autre outil sans marqueur choisi. Entre-temps vous pouvez la fermer (croix, <kbd>Échap</kbd>) ou la rouvrir (menu Fenêtre, groupe Outils, tant qu'une pièce est ouverte). Elle apparaît la première fois contre le bord droit de la vue, sous les barres ; déplacée, elle garde sa nouvelle place. Elle rappelle « kit / pièce (kind, vN) » et la dernière réponse du serveur, puis comporte trois sections.</p>
%(f1)s
<h2>Marqueur à poser</h2>
<table class="ref"><thead><tr><th>Champ</th><th>Détail</th></tr></thead><tbody>
<tr><td class="t">Type</td><td>Le type du marqueur (chapitre 7).</td></tr>
<tr><td class="t">Identifiant (vide : automatique)</td><td>32 caractères au plus ; vide : <code>&lt;type&gt;_&lt;n&gt;</code>.</td></tr>
<tr><td class="t">Orientation</td><td>Seulement si le type en accepte une : auto, north, east, south, west, up, down. « auto » prend la face cliquée.</td></tr>
<tr><td class="t">Paramètres</td><td>Un champ par paramètre du type, selon son type : entier ou nombre (avec bornes), durée en secondes, case à cocher, identifiant ou objets (texte), choix (liste). Les objets d'un coffre s'écrivent <code>minecraft:bread*3, minecraft:emerald</code>.</td></tr>
</tbody></table>
<ul>
<li><strong>Validation en direct</strong> : « Marqueur valide », ou les raisons du refus, avec le même lecteur et le même validateur que les kits.</li>
<li>Seuls les paramètres <strong>différents de leur défaut</strong> sont envoyés, comme dans un manifeste écrit à la main.</li>
<li><strong>Marqueur choisi</strong> : <kbd>Reprendre</kbd> charge ses valeurs dans les champs ; <kbd>Appliquer</kbd> les applique sur place (position et liens gardés) ; <kbd>Retirer</kbd> le supprime.</li>
</ul>
<h2>Marqueurs de la pièce</h2>
<p>La liste « Choisi » : chaque entrée s'écrit « id (type) -&gt; liens ». « Aucun marqueur » si la pièce n'en a pas. Choisir un marqueur le met en évidence (cadre blanc).</p>
<h2>Pièce</h2>
<ul>
<li>« La pièce peut être enregistrée », ou « Enregistrement refusé tant que : » suivi des problèmes renvoyés par le serveur.</li>
<li>Case <em>Exporter aussi vers les sources (dev)</em> : développement seulement (chapitre 11).</li>
<li>Boutons <kbd>Enregistrer</kbd> et <kbd>Fermer</kbd>, qui font comme ceux de la barre.</li>
</ul>
""" % {'f1': fig('fenetre-marqueur', "L'outil Marqueur actif : la fenêtre Marqueur s'ouvre contre le bord droit, sous la barre du mode.", found, half=True)}))

    C.append((7, 'var(--yellow)', 'Les marqueurs', 'Une fiche par type : forme, orientation, paramètres.', """
<p>Un marqueur décrit ce qui vit dans une pièce pendant la partie. Chaque marqueur a un <code>id</code> unique dans la pièce, un type, une position (point) ou une zone (boîte, bornes comprises), parfois une orientation, des paramètres et des liens. Les durées s'écrivent en secondes. Un paramètre absent prend son défaut.</p>
<p>Les marqueurs subissent la même rotation que leur pièce à la génération : position, zone et orientation horizontale tournent avec les blocs (<code>up</code> et <code>down</code> ne bougent pas). Dans l'atelier, la pièce est sans rotation.</p>
<p>La pastille de couleur de chaque fiche est celle des surimpressions (chapitre 9). Les valeurs par défaut sont affichées telles qu'elles sont dans la fenêtre.</p>
""" + marker_sheets()))

    C.append((8, 'var(--blue)', 'Liens', 'Qui peut viser qui.', """
<p>Un lien relie un marqueur déclencheur à sa cible. Le sens permis dépend des types :</p>
<table class="ref"><thead><tr><th>Source</th><th>Peut viser</th></tr></thead><tbody>
<tr><td class="t"><code>lever</code></td><td><code>hidden_door</code></td></tr>
<tr><td class="t"><code>trigger_zone</code></td><td><code>hidden_door</code>, <code>wave_trigger</code>, et les pièges (<code>arrow_trap</code>, <code>spike_trap</code>, <code>fire_jet</code>, <code>pit</code>) en déclenchement <code>linked</code></td></tr>
<tr><td class="t"><code>wave_trigger</code></td><td><code>mob_spawn</code></td></tr>
<tr><td class="t">les autres types</td><td>aucun lien sortant</td></tr>
</tbody></table>
<h2>Sens automatique</h2>
<p>Avec l'outil Lien, on clique A puis B. Si A &rarr; B est permis, le lien est posé ainsi. Sinon, si seul B &rarr; A est permis (on a cliqué la porte, puis son levier), le lien est posé dans ce sens. Si aucun sens n'est permis, la réponse est <code>LINK_REFUSED</code>. Refaire le même lien le <strong>retire</strong>.</p>
<h2>Exigences</h2>
<ul>
<li>Un levier ou une zone de déclenchement sans aucun lien est refusé.</li>
<li>Un piège <code>linked</code> ou une vague doit être visé par une zone de déclenchement ; une zone ne peut viser qu'un piège <code>linked</code>.</li>
<li>Un lien ne peut pas viser un marqueur absent, ni le marqueur lui-même.</li>
</ul>
<div class="tip"><b>Exemple.</b> Un levier, une porte secrète : cliquez la porte puis le levier (ou l'inverse) avec l'outil Lien. Une plaque piégée : une <code>trigger_zone</code> reliée à un <code>fire_jet</code> en <code>linked</code> et à un <code>wave_trigger</code> relié à deux <code>mob_spawn</code>.</div>
"""))

    C.append((9, 'var(--orange)', 'Surimpressions', 'Ce que l\'on voit dans le monde.', """
<p>Tant que l'éditeur est actif, la pièce est annotée dans le monde. Les surimpressions sont recalculées à chaque nouvel état reçu du serveur.</p>
<table class="ref"><thead><tr><th>Élément</th><th>Rendu</th><th>Couleur</th></tr></thead><tbody>
<tr><td class="t">Pièce</td><td>Contour, nom, kit et version (« kit / pièce (vN) »)</td><td><span class="sw" style="background:#e8e4da"></span>blanc cassé</td></tr>
<tr><td class="t">Cellules</td><td>Grille de 16³, si la pièce a plusieurs cellules</td><td><span class="sw" style="background:#8a90a0"></span>gris</td></tr>
<tr><td class="t">Portes</td><td>Ouverture au contrat (sol à y = 4, blocs 5 à 10, 5 de haut) avec le nom de la face</td><td><span class="sw" style="background:#46e08a"></span>vert</td></tr>
<tr><td class="t">Apparitions</td><td>Cadre et étiquette « type : id [orientation] » (<code>mob_spawn</code>, <code>boss_spawn</code>)</td><td><span class="sw" style="background:#ff5a5a"></span>rouge</td></tr>
<tr><td class="t">Coffres, repos</td><td>Idem (<code>chest</code>, <code>rest_point</code>)</td><td><span class="sw" style="background:#ffc447"></span>or</td></tr>
<tr><td class="t">Pièges</td><td>Idem (<code>arrow_trap</code>, <code>spike_trap</code>, <code>fire_jet</code>, <code>pit</code>)</td><td><span class="sw" style="background:#ff8a2a"></span>orange</td></tr>
<tr><td class="t">Passages</td><td>Idem (<code>hidden_door</code>, <code>lever</code>, <code>trigger_zone</code>)</td><td><span class="sw" style="background:#4cc3ff"></span>bleu</td></tr>
<tr><td class="t">Vagues</td><td>Idem (<code>wave_trigger</code>)</td><td><span class="sw" style="background:#c77dff"></span>violet</td></tr>
<tr><td class="t">Liens</td><td>Une ligne entre les centres, de la couleur de la source</td><td>celle de la source</td></tr>
<tr><td class="t">Marqueur choisi</td><td>Cadre supplémentaire</td><td><span class="sw" style="background:#fff;border:1px solid #888"></span>blanc</td></tr>
</tbody></table>
"""))

    C.append((10, 'var(--green)', 'Validation et messages', 'Ce qui est refusé, et ce que dit le serveur.', """
<h2>Règles de validation</h2>
<p>Les mêmes règles valent à la pose (le serveur revalide tout), à l'enregistrement et au chargement d'un kit. Un marqueur ou une pièce est refusé, avec la raison, si :</p>
<ul>
<li>le type, un champ ou un paramètre est inconnu, ou une valeur est mal typée ou hors limites ;</li>
<li>la position sort de la pièce (de 0 à taille &minus; 1), ou une porte secrète ou une fosse dépasse 1 024 blocs ;</li>
<li><code>facing</code> manque alors qu'il est obligatoire, ou est donné à un type qui n'en a pas l'usage ;</li>
<li>deux marqueurs ont le même <code>id</code> (<code>a-z</code>, <code>0-9</code>, <code>_</code>, 32 caractères au plus) ;</li>
<li>un lien vise un <code>id</code> absent, le marqueur lui-même ou un type non accepté ;</li>
<li>un levier ou une zone n'a aucun lien ; un piège <code>linked</code> ou une vague n'est visé par aucune zone de déclenchement ; une zone vise un piège qui n'est pas <code>linked</code> ;</li>
<li>un paramètre est écrit sans servir (<code>interval_seconds</code> d'un piège <code>linked</code>, <code>cooldown_seconds</code> d'une zone <code>once</code>) ;</li>
<li>un coffre n'a ni <code>loot_table</code> ni <code>items</code>, ou a les deux ;</li>
<li>une pièce a à la fois des points <code>wave_spawns</code> et des <code>mob_spawn</code>, ou <code>boss_spawns</code> et <code>boss_spawn</code> ; un <code>boss_spawn</code> est hors d'une salle de boss.</li>
</ul>
<p>À l'enregistrement, une <strong>porte bouchée</strong> (un bloc solide dans l'ouverture d'une sortie) est aussi refusée. Les raisons sont écrites en français par le validateur des kits.</p>
<h2>Les messages du serveur</h2>
<p>La barre et la fenêtre Marqueur affichent la dernière réponse, suivie, s'il y en a un, d'un détail après deux-points.</p>
""" + answers_table()))

    C.append((11, 'var(--violet)', 'Enregistrer', 'Du bouton au datapack.', """
<p>Le bouton <strong>Enregistrer</strong> (barre ou fenêtre Marqueur ; ou <code>/arcadia_dungeon editor save</code>) fait, dans l'ordre :</p>
<ol class="steps">
<li><strong>Refuse</strong>, avec les raisons, si un marqueur est invalide, si le kit obtenu ne se relit pas, ou si une porte est bouchée.</li>
<li><strong>Lit les blocs</strong> de la pièce (entités exclues).</li>
<li><strong>Écrit</strong> dans <code>&lt;monde&gt;/datapacks/arcadia_dungeon_kits/</code> : <code>pack.mcmeta</code>, la structure (<code>data/&lt;ns&gt;/structure/…nbt</code>) et le manifeste (<code>data/&lt;ns&gt;/dungeon_kit/&lt;kit&gt;.json</code>). Seuls les marqueurs de la pièce et <code>version</code> (+ 1) changent. Un kit en schéma 1 passe en schéma 2.</li>
<li><strong>Remplace</strong> le kit et la structure dans le serveur : la génération suivante les utilise, sans <code>/reload</code>.</li>
</ol>
%(f1)s
<ul>
<li>Le <strong>jar n'est jamais réécrit</strong>.</li>
<li>Un datapack du monde passe devant les ressources du mod. Il est activé automatiquement au démarrage suivant ou par <code>/reload</code>.</li>
<li><strong>Supprimer le dossier</strong> <code>arcadia_dungeon_kits</code> rend la version du mod.</li>
<li>Changer des marqueurs ou des blocs change les donjons produits pour une même seed.</li>
</ul>
<h2>Exporter vers les sources (développement)</h2>
<p>La case « Exporter aussi vers les sources (dev) » n'existe qu'en développement. Elle écrit aussi le manifeste et la structure dans <code>neoforge/src/main/resources</code>. Le kit de test est produit par <code>tools/kit/generate_test_kit.py</code>, qui l'écrase : il faut reporter les changements dans le script, sinon le test témoin et les tests du kit dérivent.</p>
<div class="warn"><b>Fermer sans enregistrer.</b> Ce qui n'est pas enregistré est perdu à la fermeture. Une déconnexion ferme aussi la session.</div>
""" % {'f1': fig('enregistre', 'Après l\'enregistrement : la pièce est « Enregistrée » et la version du kit a augmenté.', found, half=True)}))

    C.append((12, 'var(--teal)', 'Bonnes pratiques', 'Éviter les refus et les surprises.', """
<h2>Les portes au contrat</h2>
<p>Deux pièces voisines se raccordent parce que toutes les portes suivent le même contrat, dans la cellule de la sortie :</p>
<ul>
<li>le <strong>sol</strong> est à <code>y = 4</code> dans la cellule ;</li>
<li>l'<strong>ouverture</strong> couvre les blocs <strong>5 à 10</strong> le long du mur (6 de large), sur <strong>5 de haut</strong> (de y = 5 à y = 9), dans le bloc de bord de la pièce ;</li>
<li>ne <strong>jamais boucher</strong> une ouverture : l'enregistrement est refusé.</li>
</ul>
<figure class="half">%(door)s<figcaption>Vue de face d'un mur de 16 blocs : l'ouverture au contrat.</figcaption></figure>
<p>La surimpression verte (chapitre 9) montre l'ouverture : tout ce qui est solide dedans doit disparaître.</p>
<h2>Les autres règles</h2>
<ul>
<li><strong>Cellules de 16 × 16 × 16</strong> : la taille d'une pièce est un nombre de cellules. Le kit doit fermer lui-même ses pièces : rien ne doit donner sur le vide.</li>
<li><strong>Pas de rotation dans l'atelier</strong> : la pièce est éditée telle qu'elle est écrite ; les marqueurs tournent avec elle à la génération.</li>
<li><strong>Identifiants</strong> en <code>a-z0-9_</code>, 32 caractères au plus, uniques dans la pièce : donnez des noms parlants (<code>vault_door</code>).</li>
<li><strong>128 marqueurs</strong> au plus par pièce.</li>
<li><strong>Enregistrez souvent</strong> : « Non enregistrée » dans la barre vous le rappelle. Posez les marqueurs avant les liens : un levier ou une zone sans lien bloque l'enregistrement.</li>
</ul>
""" % {'door': DOOR_SVG}))

    C.append((13, 'var(--orange)', 'Dépannage', 'Quand quelque chose ne va pas.', """
<table class="ref"><thead><tr><th>Symptôme</th><th>Cause et remède</th></tr></thead><tbody>
<tr><td class="t">Pas de menu Mode dans le menu Éditeur</td><td>ArcadiaBuild est absent ou trop ancien : il faut la version %(ab)s ou plus récente, sur le client <em>et</em> sur le serveur.</td></tr>
<tr><td class="t"><code>NOT_ALLOWED</code> « Réservé aux opérateurs »</td><td>Il faut être opérateur de niveau 2 et avoir les nœuds <code>arcadiabuild.use</code> et <code>arcadiabuild.tool.arcadia_dungeon.editor_*</code> (chapitre 1).</td></tr>
<tr><td class="t"><code>NO_DIMENSION</code></td><td>La dimension des donjons n'est pas chargée : l'atelier ne peut pas s'ouvrir. Il n'y a pas de repli sur le monde courant.</td></tr>
<tr><td class="t"><code>RATE_LIMITED</code> « Trop rapide »</td><td>Attendre un instant : 2 ticks entre deux actions, 20 pour ouvrir, enregistrer ou fermer. Pendant une question, la barre continue seule après l'enregistrement.</td></tr>
<tr><td class="t">Enregistrement refusé : porte bouchée</td><td>Un bloc solide est dans l'ouverture d'une sortie. Retirez-le (ouverture : blocs 5 à 10, y de 5 à 9, sol à y = 4).</td></tr>
<tr><td class="t"><code>PIECE_BUSY</code> pièce occupée</td><td>Un autre opérateur édite cette pièce. Une seule session par pièce.</td></tr>
<tr><td class="t"><code>WORKSHOP_FULL</code></td><td>16 sessions sont ouvertes : attendre qu'une soit fermée.</td></tr>
<tr><td class="t">Après un arrêt brutal du serveur</td><td>Les blocs et les chunks forcés de l'atelier restent en place. La prochaine ouverture du même emplacement les nettoie.</td></tr>
<tr><td class="t">Le kit ne change pas</td><td>Un kit invalide est ignoré avec la raison dans le journal du serveur. Vérifier aussi qu'un datapack <code>arcadia_dungeon_kits</code> ancien ne passe pas devant.</td></tr>
</tbody></table>
<h2>Limites connues</h2>
<ul>
<li>Il n'existe pas de validateur de traversée dans le mod : l'enregistrement ne vérifie que l'ouverture des portes, pas qu'on peut traverser la pièce.</li>
<li>Les raisons de refus sont en français, quelle que soit la langue du jeu.</li>
<li>La structure enregistrée remplace le gabarit en cache : un donjon en cours de construction au même moment peut mêler l'ancienne et la nouvelle version de la pièce.</li>
<li>Une pièce est éditée sans rotation ; les marqueurs tournent avec elle à la génération.</li>
</ul>
""" % {'ab': AB_VERSION}))
    return C


CSS = """
  @page { size: A4; margin: 20mm 17mm 20mm 17mm;
    @bottom-center { content: counter(page); font-family: "Segoe UI", sans-serif; font-size: 9pt; color: #7a869a; }
    @bottom-left { content: "Éditeur de donjon — Arcadia Dungeon"; font-family: "Segoe UI", sans-serif; font-size: 8pt; color: #a3adbd; } }
  @page cover { margin: 0; @bottom-center { content: none; } @bottom-left { content: none; } }
  :root { --ink: #1c2434; --soft: #55607a; --blue: #2f5fd0; --deep: #162c70; --line: #dfe5f0; --tint: #f3f6fc;
          --orange: #f5a623; --violet: #7c5cdc; --green: #2f9e62; --pink: #d6529f; --teal: #1fa3a3; --yellow: #c79a12; }
  * { box-sizing: border-box; }
  html { -webkit-print-color-adjust: exact; print-color-adjust: exact; }
  body { font-family: "Segoe UI", "Helvetica Neue", Arial, sans-serif; font-size: 10.4pt; line-height: 1.5; color: var(--ink); margin: 0; }
  p { margin: 0 0 7pt; }
  h1, h2, h3 { font-family: "Segoe UI Semibold", "Segoe UI", sans-serif; font-weight: 600; break-after: avoid; }
  ul, ol { margin: 0 0 8pt; padding-left: 16pt; } li { margin-bottom: 2.5pt; }
  strong { font-family: "Segoe UI Semibold", "Segoe UI", sans-serif; font-weight: 600; }
  code { font-family: Consolas, "Cascadia Mono", monospace; font-size: 9.3pt; background: #eef1f7; border-radius: 3px; padding: 0.5pt 3.5pt; color: #24345e; }
  kbd { font-family: "Segoe UI Semibold", "Segoe UI", sans-serif; font-size: 8.6pt; background: #fff; border: 1px solid #c3ccdc; border-bottom-width: 2.2px;
        border-radius: 4px; padding: 0 4.5pt; color: #27314a; white-space: nowrap; display: inline-block; line-height: 1.5; }
  .cover { page: cover; height: 297mm; width: 210mm; background: linear-gradient(135deg, #4f8f6a 0%, #2f5fd0 45%, #162c70 100%); color: #fff;
           display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; break-after: page; position: relative; }
  .cover img.logo { width: 52mm; height: 52mm; border-radius: 11mm; box-shadow: 0 10mm 22mm rgba(8,20,60,.45); margin-bottom: 8mm; }
  .cover h1 { font-size: 46pt; margin: 6mm 0 2mm; letter-spacing: -0.5pt; }
  .cover .sub { font-size: 16pt; opacity: .95; max-width: 140mm; }
  .cover .foot { position: absolute; bottom: 16mm; left: 0; right: 0; font-size: 10pt; opacity: .85; }
  .cover .pill { display: inline-block; border: 1px solid rgba(255,255,255,.55); border-radius: 20pt; padding: 2pt 11pt; margin: 0 3pt; }
  .chapter { break-before: page; }
  .chead { display: flex; align-items: center; gap: 11pt; border-bottom: 2.5px solid var(--c, var(--blue)); padding-bottom: 8pt; margin-bottom: 12pt; }
  .chead .num { font-family: "Segoe UI Semibold", sans-serif; font-size: 22pt; color: #fff; background: var(--c, var(--blue)); border-radius: 9pt; min-width: 34pt; height: 34pt;
                display: flex; align-items: center; justify-content: center; }
  .chead h1 { font-size: 22pt; margin: 0; line-height: 1.15; }
  .chead .lead { font-size: 10pt; color: var(--soft); margin: 1pt 0 0; }
  h2 { font-size: 14pt; margin: 17pt 0 6pt; color: var(--ink); }
  h2::before { content: ""; display: inline-block; width: 5pt; height: 12pt; background: var(--c, var(--blue)); border-radius: 2pt; margin-right: 7pt; vertical-align: -1pt; }
  .tip, .warn, .note { border-radius: 7pt; padding: 8pt 11pt; margin: 9pt 0; break-inside: avoid; font-size: 9.9pt; }
  .tip { background: #edf8f1; border-left: 4px solid var(--green); }
  .warn { background: #fff5e3; border-left: 4px solid var(--orange); }
  .note { background: var(--tint); border-left: 4px solid var(--blue); }
  table { border-collapse: collapse; width: 100%; margin: 7pt 0 11pt; font-size: 9.4pt; break-inside: auto; }
  thead { display: table-header-group; }
  tr { break-inside: avoid; }
  th { text-align: left; background: var(--c, var(--blue)); color: #fff; font-family: "Segoe UI Semibold", sans-serif; font-weight: 600; padding: 5pt 8pt; }
  th:first-child { border-radius: 5pt 0 0 0; } th:last-child { border-radius: 0 5pt 0 0; }
  td { padding: 4.5pt 8pt; border-bottom: 1px solid var(--line); vertical-align: top; }
  tbody tr:nth-child(even) td { background: #f8fafd; }
  td.t { font-family: "Segoe UI Semibold", sans-serif; }
  .small { font-size: 8.6pt; color: var(--soft); font-family: "Segoe UI", sans-serif; font-weight: 400; }
  figure { margin: 10pt 0 12pt; break-inside: avoid; text-align: center; }
  figure img, figure svg { width: 100%; height: auto; border-radius: 6pt; border: 1px solid #cfd6e4; box-shadow: 0 2pt 7pt rgba(20,40,90,.13); }
  figure.half img, figure.half svg { width: 70%; }
  figcaption { font-size: 8.9pt; color: var(--soft); margin-top: 5pt; font-style: italic; }
  ol.steps { list-style: none; padding: 0; counter-reset: s; margin: 8pt 0 10pt; }
  ol.steps li { counter-increment: s; position: relative; padding: 0 0 6pt 27pt; break-inside: avoid; }
  ol.steps li::before { content: counter(s); position: absolute; left: 0; top: 0.5pt; width: 17pt; height: 17pt; border-radius: 50%; background: var(--c, var(--blue)); color: #fff;
                        font-family: "Segoe UI Semibold", sans-serif; font-size: 9pt; display: flex; align-items: center; justify-content: center; }
  .toc { break-after: page; }
  .toc h1 { font-size: 24pt; margin: 0 0 8pt; }
  .toc .row { display: flex; align-items: baseline; gap: 10pt; padding: 4.2pt 0; border-bottom: 1px solid var(--line); break-inside: avoid; }
  .toc .n { font-family: "Segoe UI Semibold", sans-serif; color: #fff; background: var(--c); border-radius: 6pt; min-width: 22pt; text-align: center; font-size: 10.5pt; padding: 1pt 0; }
  .toc .t { font-family: "Segoe UI Semibold", sans-serif; font-size: 11pt; min-width: 170pt; }
  .toc .d { color: var(--soft); font-size: 9pt; }
  .sw { display: inline-block; width: 9pt; height: 9pt; border-radius: 2pt; margin-right: 5pt; vertical-align: -1pt; }
  .mk { border: 1px solid var(--line); border-left: 5px solid var(--m); border-radius: 7pt; padding: 8pt 11pt 2pt; margin: 11pt 0; }
  .mkh { display: flex; align-items: center; gap: 8pt; margin-bottom: 4pt; break-after: avoid; }
  .mkh .dot { width: 11pt; height: 11pt; border-radius: 50%; background: var(--m); flex: none; }
  .mkh .tid { font-size: 11.5pt; font-weight: bold; background: none; padding: 0; }
  .mkh .mkn { color: var(--soft); }
  .mkh .fam { margin-left: auto; font-size: 8.6pt; color: #fff; background: var(--m); border-radius: 10pt; padding: 0 8pt; }
  .mk table { font-size: 8.9pt; margin: 4pt 0 8pt; }
  .mk table.meta td { border: none; padding: 1.5pt 8pt 1.5pt 0; background: none !important; }
  .mk table.meta { margin: 2pt 0 4pt; }
  .mk { break-inside: auto; }
"""


def build_html(found):
    chs = chapters(found)
    toc = ''.join('<div class="row" style="--c:%s"><span class="n">%d</span><span class="t">%s</span><span class="d">%s</span></div>'
                  % (col, n, title, lead) for n, col, title, lead, _ in chs)
    body = ''.join('<section class="chapter" style="--c:%s"><div class="chead"><div class="num">%d</div><div><h1>%s</h1><p class="lead">%s</p></div></div>%s</section>'
                   % (col, n, title, lead, b) for n, col, title, lead, b in chs)
    logo = ''
    for cand in ('neoforge/src/main/resources/logo.png',):
        p = os.path.join(ROOT, cand)
        if os.path.exists(p):
            shutil.copyfile(p, os.path.join(IMG, 'logo.png'))
            logo = '<img class="logo" src="img/logo.png" alt="">'
    return ('<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>Éditeur de donjon — Arcadia Dungeon</title><style>%s</style></head><body>'
            '<section class="cover">%s<h1>Éditeur de donjon</h1><div class="sub">Arcadia Dungeon — manuel de l\'éditeur de salles</div>'
            '<div class="foot"><span class="pill">Version %s</span><span class="pill">ArcadiaBuild %s</span><span class="pill">NeoForge 1.21.1</span></div></section>'
            '<section class="toc"><h1>Sommaire</h1>%s</section>%s</body></html>'
            % (CSS, logo, VERSION, AB_VERSION, toc, body))


def main():
    found, missing = copy_shots()
    with io.open(HTML, 'w', encoding='utf-8', newline='\n') as f:
        f.write(build_html(found))
    print('HTML :', HTML)
    print('Captures utilisées :', ', '.join(found) or 'aucune')
    print('Remplacées par un schéma :', ', '.join(missing) or 'aucune')
    if not os.path.exists(EDGE):
        print('Edge introuvable :', EDGE)
        return 1
    profile = os.path.join(ROOT, '_temp', 'edge-profile')
    os.makedirs(profile, exist_ok=True)
    if os.path.exists(PDF):
        os.remove(PDF)
    subprocess.run([EDGE, '--headless', '--disable-gpu', '--no-pdf-header-footer', '--user-data-dir=' + profile,
                    '--print-to-pdf=' + PDF, 'file:///' + HTML.replace('\\', '/')], check=False, timeout=180,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    if not os.path.exists(PDF):
        print('PDF non généré')
        return 1
    from pypdf import PdfReader
    print('PDF :', PDF, '-', len(PdfReader(PDF).pages), 'pages')
    return 0


if __name__ == '__main__':
    sys.exit(main())
