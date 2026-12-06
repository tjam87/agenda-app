# Agenda

App Android de tarefas diárias com ditado por voz, vista de dia, mês e ano, e lembretes que tocam mesmo com a app fechada.

**Descarregar a APK:** https://github.com/tjam87/agenda-app/releases/latest/download/agenda.apk

- `www/index.html`: a app em si (também abre no Chrome para testar; aí os lembretes só tocam com a página aberta).
- `android/`: invólucro nativo leve. O microfone usa o reconhecimento de voz do Android. Os lembretes usam alarmes do sistema, que voltam a ser marcados depois de reiniciar o telemóvel.

## Exemplos de frases

- "amanhã às 15h ligar ao dentista"
- "sexta às 9 reunião com o banco, lembra-me 1 hora antes"
- "todas as segundas às 8:30 ginásio"
- "tomar o comprimido todos os dias às 22h"
- "dia 20 às 3 da tarde cortar o cabelo"
- "daqui a 2 semanas consulta às 10 e meia"

## Como é gerada a APK

Cada alteração na branch `main` corre o workflow `.github/workflows/apk.yml`. Ele compila a APK e publica-a em Releases > latest > `agenda.apk`.

Todas as versões são assinadas com a mesma chave (`android/agenda.keystore`, criada na primeira compilação). Assim cada APK nova instala por cima da antiga sem apagar as tarefas.
