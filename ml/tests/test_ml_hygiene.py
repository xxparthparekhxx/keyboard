"""CPU-only hygiene tests for S10 (seed reproducibility, recall@k, labels, docstrings)."""
import random
import sys
from pathlib import Path

import numpy as np
import torch

ML_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ML_ROOT))


def test_tune_scoring_recall_respects_k():
    from tools.tune_scoring import recall

    cands = [
        [("miss", 0.0, 0.0, 1), ("hit", -0.5, 0.0, 1)],
        [("other", 0.0, 0.0, 1), ("second", -0.2, 0.0, 1)],
    ]
    targets = ["hit", "missing"]
    # "hit" is at rank 2 (index 1), so recall@1 must be 0.0, not 0.5.
    assert recall(cands, 1, targets) == 0.0
    assert recall(cands, 2, targets) == 0.5


def test_train_seed_flag_and_reproducibility():
    from swipe.train import parse_args, seed_everything

    assert parse_args([]).seed == 0
    assert parse_args(["--seed", "123"]).seed == 123

    seed_everything(42)
    py_a = random.random()
    np_a = np.random.rand(4)
    th_a = torch.rand(4)

    seed_everything(42)
    py_b = random.random()
    np_b = np.random.rand(4)
    th_b = torch.rand(4)

    assert py_a == py_b
    assert np.array_equal(np_a, np_b)
    assert torch.equal(th_a, th_b)


def test_eval_scripts_do_not_label_default_lexicon_app35k():
    for rel in ("tools/eval_neural.py", "tools/eval_baseline.py"):
        text = (ML_ROOT / rel).read_text(encoding="utf-8")
        assert "app35k" not in text, f"{rel} still labels the default lexicon app35k"


def test_baseline_docstring_does_not_cite_missing_verify_parity():
    text = (ML_ROOT / "swipe" / "baseline.py").read_text(encoding="utf-8")
    assert "tools/verify_parity" not in text
