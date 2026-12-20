#!/bin/bash
# upload_to_hf.sh — Upload model weights and lexicon to Hugging Face
#
# Prerequisites:
#   Install the hf CLI: https://huggingface.co/docs/huggingface_hub/guides/cli
#   hf auth login
#
# Usage:
#   ./ml/upload_to_hf.sh [REPO_ID]
#
# Example:
#   ./ml/upload_to_hf.sh xxparthparekhxx/compose-keyboard-swipe-encoder

set -euo pipefail

REPO_ID="${1:-xxparthparekhxx/compose-keyboard-swipe-encoder}"
ENCODER_FILE="ml/fixtures/swipe_encoder.bin"
LEXICON_FILE="app/src/main/assets/swipe_words.txt"
MODEL_CARD="ml/MODEL_CARD.md"

echo "╔════════════════════════════════════════════════════════╗"
echo "║  Compose Keyboard — Hugging Face Model Upload         ║"
echo "╚════════════════════════════════════════════════════════╝"
echo ""
echo "Repository: $REPO_ID"
echo ""

# Check prerequisites
if command -v hf &> /dev/null; then
    HF_CMD="hf"
elif command -v huggingface-cli &> /dev/null; then
    HF_CMD="huggingface-cli"
else
    echo "❌ Neither 'hf' nor 'huggingface-cli' found. Install with: pip install huggingface_hub"
    exit 1
fi

# Check that the files exist
if [ ! -f "$ENCODER_FILE" ]; then
    echo "❌ $ENCODER_FILE not found."
    echo "   Run the export first: python ml/tools/export_weights.py"
    exit 1
fi

if [ ! -f "$LEXICON_FILE" ]; then
    echo "❌ $LEXICON_FILE not found."
    exit 1
fi

# Create repo if it doesn't exist (ignore error if it already exists)
echo "📦 Creating repository (if needed)..."
$HF_CMD repo create "$(basename "$REPO_ID")" --type model 2>/dev/null || true

# Upload the model card as README.md
echo "📄 Uploading model card..."
$HF_CMD upload "$REPO_ID" "$MODEL_CARD" README.md --repo-type model

# Upload the encoder weights
echo "🧠 Uploading swipe_encoder.bin ($(du -h "$ENCODER_FILE" | cut -f1))..."
$HF_CMD upload "$REPO_ID" "$ENCODER_FILE" swipe_encoder.bin --repo-type model

# Upload the lexicon
echo "📖 Uploading swipe_words.txt ($(du -h "$LEXICON_FILE" | cut -f1))..."
$HF_CMD upload "$REPO_ID" "$LEXICON_FILE" swipe_words.txt --repo-type model

echo ""
echo "✅ Upload complete!"
echo ""
echo "🔗 View your model: https://huggingface.co/$REPO_ID"
echo ""
echo "📥 Download commands:"
echo "   curl -L https://huggingface.co/$REPO_ID/resolve/main/swipe_encoder.bin -o swipe_encoder.bin"
echo "   curl -L https://huggingface.co/$REPO_ID/resolve/main/swipe_words.txt -o swipe_words.txt"
