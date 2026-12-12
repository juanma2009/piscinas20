#!/usr/bin/env python3
"""Informe de SonarCloud para un PR (o para master).

Consulta la API publica de SonarCloud (proyecto publico, no hace falta token;
si se define el secreto opcional SONAR_TOKEN se envia como Bearer) y:
  - escribe el informe en Markdown en la salida estandar del job y en
    $GITHUB_STEP_SUMMARY;
  - si hay numero de PR y GITHUB_TOKEN, crea o actualiza UN unico comentario en
    el PR, localizado por el marcador HTML oculto MARCADOR.

Variables de entorno:
  SONAR_PROJECT   clave del proyecto (por defecto juanma2009_piscinas20)
  PR_NUMBER       numero de PR; vacio = rama master
  SONAR_BRANCH    rama si no hay PR (por defecto master)
  SONAR_TOKEN     opcional
  GITHUB_TOKEN, GITHUB_REPOSITORY   para publicar el comentario
  SOLO_LOG        si vale "1", no publica comentario (solo log/resumen)
"""
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

SONAR = "https://sonarcloud.io"
MARCADOR = "<!-- sonar-informe:p165 -->"
MAX_FILAS = 200  # un comentario de GitHub admite ~65k caracteres

PROYECTO = os.environ.get("SONAR_PROJECT") or "juanma2009_piscinas20"
PR = (os.environ.get("PR_NUMBER") or "").strip()
RAMA = os.environ.get("SONAR_BRANCH") or "master"


def _get(url, headers):
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def sonar(path, params):
    headers = {"Accept": "application/json"}
    token = os.environ.get("SONAR_TOKEN")
    if token:
        headers["Authorization"] = "Bearer " + token
    ambito = {"pullRequest": PR} if PR else {"branch": RAMA}
    query = urllib.parse.urlencode({**params, **ambito})
    return _get(f"{SONAR}{path}?{query}", headers)


def paginado(path, params, clave):
    resultado, pagina = [], 1
    while True:
        datos = sonar(path, {**params, "ps": 500, "p": pagina})
        resultado.extend(datos.get(clave, []))
        total = datos.get("paging", {}).get("total", datos.get("total", 0))
        if pagina * 500 >= total or not datos.get(clave):
            return resultado
        pagina += 1


def celda(texto):
    return str(texto or "").replace("|", "\\|").replace("\n", " ").strip()


def fichero(componente, linea):
    ruta = (componente or "").split(":", 1)[-1]
    return f"{ruta}:{linea}" if linea else ruta


ORDEN_SEV = {"BLOCKER": 0, "CRITICAL": 1, "MAJOR": 2, "MINOR": 3, "INFO": 4}
ORDEN_TIPO = {"BUG": 0, "VULNERABILITY": 1, "CODE_SMELL": 2}


def construir_informe():
    ambito = f"PR #{PR}" if PR else f"rama `{RAMA}`"
    enlace_param = f"pullRequest={PR}" if PR else f"branch={RAMA}"
    lineas = [MARCADOR, f"## Informe de SonarCloud ({ambito})", ""]

    try:
        estado = sonar("/api/qualitygates/project_status", {"projectKey": PROYECTO})
        ps = estado.get("projectStatus", {})
        lineas.append(f"**Quality gate:** `{ps.get('status', '?')}`")
        fallidas = [c for c in ps.get("conditions", []) if c.get("status") == "ERROR"]
        for c in fallidas:
            lineas.append(f"- Falla `{c.get('metricKey')}`: valor {c.get('actualValue')} "
                          f"(umbral {c.get('comparator')} {c.get('errorThreshold')})")
    except urllib.error.HTTPError as e:
        lineas.append(f"**Quality gate:** no disponible (HTTP {e.code}).")
    lineas.append("")

    issues = paginado("/api/issues/search", {
        "componentKeys": PROYECTO, "resolved": "false", "sinceLeakPeriod": "true",
    }, "issues")
    issues.sort(key=lambda i: (ORDEN_TIPO.get(i.get("type"), 9),
                               ORDEN_SEV.get(i.get("severity"), 9),
                               i.get("component", ""), i.get("line") or 0))
    resumen = {}
    for i in issues:
        resumen[i.get("type")] = resumen.get(i.get("type"), 0) + 1
    lineas.append(f"### Issues abiertas en código nuevo: {len(issues)} "
                  + ("(" + ", ".join(f"{k}: {v}" for k, v in sorted(resumen.items())) + ")"
                     if resumen else ""))
    lineas.append("")
    if issues:
        lineas.append("| Tipo | Severidad | Regla | Fichero:línea | Mensaje |")
        lineas.append("|---|---|---|---|---|")
        for i in issues[:MAX_FILAS]:
            lineas.append("| {} | {} | `{}` | `{}` | {} |".format(
                celda(i.get("type")), celda(i.get("severity")), celda(i.get("rule")),
                celda(fichero(i.get("component"), i.get("line"))), celda(i.get("message"))))
        if len(issues) > MAX_FILAS:
            lineas.append(f"\n_... y {len(issues) - MAX_FILAS} más (ver SonarCloud)._")
    lineas.append("")

    try:
        hotspots = paginado("/api/hotspots/search", {
            "projectKey": PROYECTO, "status": "TO_REVIEW", "inNewCodePeriod": "true",
        }, "hotspots")
    except urllib.error.HTTPError as e:
        hotspots = None
        lineas.append(f"### Security hotspots: no disponibles (HTTP {e.code}).")
    if hotspots is not None:
        lineas.append(f"### Security hotspots por revisar en código nuevo: {len(hotspots)}")
        lineas.append("")
        if hotspots:
            lineas.append("| Prioridad | Regla | Fichero:línea | Mensaje |")
            lineas.append("|---|---|---|---|")
            for h in hotspots[:MAX_FILAS]:
                lineas.append("| {} | `{}` | `{}` | {} |".format(
                    celda(h.get("vulnerabilityProbability")), celda(h.get("ruleKey")),
                    celda(fichero(h.get("component"), h.get("line"))), celda(h.get("message"))))
            if len(hotspots) > MAX_FILAS:
                lineas.append(f"\n_... y {len(hotspots) - MAX_FILAS} más (ver SonarCloud)._")
    lineas.append("")
    lineas.append(f"[Ver en SonarCloud]({SONAR}/project/issues?id={PROYECTO}&{enlace_param}"
                  "&issueStatuses=OPEN,CONFIRMED&sinceLeakPeriod=true)")
    lineas.append("")
    lineas.append("Regla del equipo: no se da un PR por listo con el quality gate en rojo "
                  "sin justificarlo en el PR.")
    lineas.append("\n---\n_Generated by [Claude Code](https://claude.ai/code)_")
    return "\n".join(lineas)


def github(method, path, cuerpo=None):
    url = f"https://api.github.com/repos/{os.environ['GITHUB_REPOSITORY']}{path}"
    datos = json.dumps(cuerpo).encode("utf-8") if cuerpo is not None else None
    req = urllib.request.Request(url, data=datos, method=method, headers={
        "Authorization": "Bearer " + os.environ["GITHUB_TOKEN"],
        "Accept": "application/vnd.github+json",
        "Content-Type": "application/json",
    })
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8") or "null")


def publicar(texto):
    existente, pagina = None, 1
    while existente is None:
        comentarios = github("GET", f"/issues/{PR}/comments?per_page=100&page={pagina}")
        if not comentarios:
            break
        existente = next((c for c in comentarios if MARCADOR in (c.get("body") or "")), None)
        pagina += 1
    if existente:
        github("PATCH", f"/issues/comments/{existente['id']}", {"body": texto})
        print(f"Comentario actualizado: {existente['html_url']}")
    else:
        nuevo = github("POST", f"/issues/{PR}/comments", {"body": texto})
        print(f"Comentario creado: {nuevo['html_url']}")


def main():
    try:
        texto = construir_informe()
    except urllib.error.HTTPError as e:
        print(f"::error::SonarCloud respondió HTTP {e.code} en {e.url}. "
              "Si el proyecto deja de ser público, define el secreto SONAR_TOKEN.")
        return 1
    except urllib.error.URLError as e:
        print(f"::error::No se pudo contactar con SonarCloud: {e.reason}")
        return 1
    print(texto)
    resumen = os.environ.get("GITHUB_STEP_SUMMARY")
    if resumen:
        with open(resumen, "a", encoding="utf-8") as f:
            f.write(texto + "\n")
    if PR and os.environ.get("SOLO_LOG") != "1" and os.environ.get("GITHUB_TOKEN"):
        publicar(texto)
    return 0


if __name__ == "__main__":
    sys.exit(main())
