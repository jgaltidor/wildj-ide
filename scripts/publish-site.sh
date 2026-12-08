#!/usr/bin/env bash
# Copies the update site built by `mvn clean verify -Psign` into a clone of the
# public update-site repository (jgaltidor/wildj-ide-updates, branch gh-pages)
# as releases/VERSION/, and rewrites the composite index at its root so that
# https://jgaltidor.github.io/wildj-ide-updates/ offers every release.
# It commits nothing: review the clone, then commit and push gh-pages.
#
# Usage: scripts/publish-site.sh VERSION SITE_CLONE
set -euo pipefail
version=${1:?usage: publish-site.sh VERSION SITE_CLONE}
clone=${2:?usage: publish-site.sh VERSION SITE_CLONE}
repo=$(cd "$(dirname "$0")/.." && pwd)
built="$repo/releng/io.github.jgaltidor.wildj.ide.site/target/repository"

[ -f "$built/artifacts.jar" ] || { echo "No built site at $built: run mvn clean verify -Psign first." >&2; exit 1; }
[ -d "$clone/.git" ] || { echo "$clone isn't a git clone." >&2; exit 1; }
if ! unzip -p "$built/artifacts.jar" artifacts.xml | grep -q "pgp.signatures"; then
    echo "The built site isn't signed (no pgp.signatures): build it with -Psign -Dgpg.keyname=..." >&2
    exit 1
fi
dest="$clone/releases/$version"
[ -e "$dest" ] && { echo "$dest exists: a released version is never replaced." >&2; exit 1; }

mkdir -p "$dest"
cp -R "$built"/. "$dest"/

releases=$(cd "$clone/releases" && ls -1 | sort -V)
count=$(echo "$releases" | wc -l | tr -d ' ')
stamp=$(($(date +%s) * 1000))
children=$(for r in $releases; do printf "    <child location='releases/%s'/>\n" "$r"; done)
for kind in Content Artifacts; do
    if [ $kind = Content ]; then pi=compositeMetadataRepository; type=CompositeMetadataRepository; impl=metadata
    else pi=compositeArtifactRepository; type=CompositeArtifactRepository; impl=artifact; fi
    cat > "$clone/composite$kind.xml" <<XML
<?xml version='1.0' encoding='UTF-8'?>
<?$pi version='1.0.0'?>
<repository name='wildj: Generalize Types with Wildcards' type='org.eclipse.equinox.internal.p2.$impl.repository.$type' version='1.0.0'>
  <properties size='2'>
    <property name='p2.timestamp' value='$stamp'/>
    <property name='p2.atomic.composite.loading' value='true'/>
  </properties>
  <children size='$count'>
$children
  </children>
</repository>
XML
done
printf 'version=1\nmetadata.repository.factory.order=compositeContent.xml,\\!\nartifact.repository.factory.order=compositeArtifacts.xml,\\!\n' > "$clone/p2.index"
touch "$clone/.nojekyll"
echo "Copied $version to $dest; the composite lists: $(echo $releases)"
