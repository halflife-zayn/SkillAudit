#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p build dist
classes=$(mktemp -d "$PWD/build/classes-XXXXXXXX")
trap 'case "$classes" in "$PWD"/build/classes-*) rm -rf -- "$classes" ;; esac' EXIT HUP INT TERM
javac --release 21 -encoding UTF-8 -Xlint:all -d "$classes" src/skillaudit/*.java SkillAudit.java SkillAuditGui.java
jar --create --file dist/skill-audit.jar --main-class SkillAuditGui -C "$classes" .
printf '%s\n' 'Built dist/skill-audit.jar'
