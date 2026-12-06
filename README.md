# Remote-TitanOS

Télécommande et lanceur d'apps pour TV Philips **Titan OS** (plateforme Novatek NT72690),
pilotée depuis le réseau local — sans root, sans flash.

Testé/ciblé : **43PUS7609/12** (chassis TPN246E, firmware 246.010.000.121, JointSpace 6.1).

## Ce que ça fait
- Lancer n'importe quelle app (Netflix, Disney+, YouTube, HBO Max, navigateur…) via **Titan MQTT** (`:8883`), ce qui contourne le `403` de JointSpace.
- Touches télécommande, volume, clavier, sources HDMI.
- Allumer (Wake-on-LAN) / éteindre.
- Ambilight, état de l'écran.

## Démarrage (preuve)
```bash
pip install requests paho-mqtt
python3 probe.py <IP_DE_LA_TV>        # diagnostic + pairing (codes affichés sur la TV)
python3 probe.py <IP> --apps          # liste des apps
python3 probe.py <IP> --launch netflix
python3 probe.py <IP> --key Standby   # éteindre
python3 probe.py <IP> --on <MAC>      # allumer
```

L'appli Android (lanceur custom) viendra ensuite, une fois le protocole validé sur la TV.

## Crédits
Protocole Titan OS MQTT reverse-engineeré par
[bedirhanyildirim/philips-titan-os-55pml9019-remote](https://github.com/bedirhanyildirim/philips-titan-os-55pml9019-remote) (MIT).
Clés JointSpace via [ha-philipsjs](https://github.com/danielperna84/ha-philipsjs).
