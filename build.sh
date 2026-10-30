#!/bin/bash
set -e

PROJECT="SpotyDownloaderMP/SpotyDownloaderMP.csproj"
OUTPUT="dist"
RIDS=(win-x64 linux-x64 linux-arm64 osx-x64 osx-arm64)

# En CI se pasa VERSION (sacada del tag) para no depender del <Version> del csproj
VERSION_ARGS=()
if [ -n "$VERSION" ]; then
  VERSION_ARGS=(-p:Version="$VERSION")
fi

echo "==> Limpiando dist anterior..."
rm -rf "$OUTPUT"
mkdir -p "$OUTPUT"

for RID in "${RIDS[@]}"; do
  # win-x64 -> windows-x64, osx-arm64 -> macos-arm64
  NAME="${RID/win-/windows-}"
  NAME="${NAME/osx-/macos-}"

  echo ""
  echo "==> Compilando para $NAME..."
  dotnet publish "$PROJECT" \
    -c Release \
    -r "$RID" \
    --self-contained true \
    -p:PublishSingleFile=true \
    -p:DebugType=None \
    -p:DebugSymbols=false \
    "${VERSION_ARGS[@]}" \
    -o "$OUTPUT/$RID"

  echo "==> Empaquetando $NAME..."
  if [[ "$RID" == win-* ]]; then
    (cd "$OUTPUT/$RID" && zip -qr "../SpotyDownloaderMP-$NAME.zip" .)
  else
    tar -czf "$OUTPUT/SpotyDownloaderMP-$NAME.tar.gz" -C "$OUTPUT/$RID" .
  fi
done

echo ""
echo "Build completado:"
du -sh "$OUTPUT"/*.tar.gz "$OUTPUT"/*.zip
