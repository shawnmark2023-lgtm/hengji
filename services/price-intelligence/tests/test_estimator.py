from __future__ import annotations

import sys
import unittest
from dataclasses import replace
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parents[1] / "src"))

from hengji_price_intelligence.contracts import EstimateRequest  # noqa: E402
from hengji_price_intelligence.estimator import estimate_price  # noqa: E402
from hengji_price_intelligence.providers import demo_quotes  # noqa: E402


class EstimatorTest(unittest.TestCase):
    def test_demo_estimate_is_visibly_non_live(self) -> None:
        request = EstimateRequest(
            currency="CNY",
            as_of=datetime(2026, 7, 15, tzinfo=timezone.utc),
            quotes=demo_quotes(),
        )

        result = estimate_price(request)

        self.assertFalse(result.live)
        self.assertIn("非实时", result.disclosure)
        self.assertIsNotNone(result.median_minor)
        self.assertEqual(4, result.sample_count)

    def test_low_confidence_hides_single_point_estimate(self) -> None:
        quote = replace(demo_quotes()[0], match_confidence=0.56)
        request = EstimateRequest(
            currency="CNY",
            as_of=datetime(2026, 7, 15, tzinfo=timezone.utc),
            quotes=(quote,),
        )

        result = estimate_price(request)

        self.assertIsNone(result.median_minor)
        self.assertIsNotNone(result.lower_quartile_minor)
        self.assertEqual("low", result.confidence_band)

    def test_removes_extreme_outlier(self) -> None:
        base = demo_quotes()
        quotes = base + (
            replace(base[0], provider_id="demo-two", price_minor=470_000),
            replace(base[0], provider_id="demo-outlier", price_minor=9_999_999),
        )
        request = EstimateRequest(
            currency="CNY",
            as_of=datetime(2026, 7, 15, tzinfo=timezone.utc),
            quotes=quotes,
        )

        result = estimate_price(request)

        self.assertEqual(5, result.sample_count)
        self.assertEqual(1, result.rejected_count)
        self.assertLess(result.upper_quartile_minor or 0, 600_000)

    def test_tightly_clustered_quotes_with_zero_mad_preserve_nearby_prices(self) -> None:
        base = replace(demo_quotes()[0], shipping_minor=0)
        quotes = (
            replace(base, provider_id="p1", price_minor=10_000),
            replace(base, provider_id="p2", price_minor=10_000),
            replace(base, provider_id="p3", price_minor=10_000),
            replace(base, provider_id="p4", price_minor=10_100),
            replace(base, provider_id="p5", price_minor=10_200),
            replace(base, provider_id="p6", price_minor=999_900),
        )
        request = EstimateRequest(
            currency="CNY",
            as_of=datetime(2026, 7, 15, tzinfo=timezone.utc),
            quotes=quotes,
        )

        result = estimate_price(request)

        self.assertEqual(5, result.sample_count)
        self.assertEqual(1, result.rejected_count)
        self.assertLess(result.upper_quartile_minor or 0, 11_000)

    def test_rejects_quotes_older_than_90_days_and_huge_integers(self) -> None:
        base = replace(demo_quotes()[0], shipping_minor=0)
        stale = replace(base, provider_id="stale", observed_at=datetime(2026, 4, 1, tzinfo=timezone.utc))
        fresh = replace(base, provider_id="fresh", observed_at=datetime(2026, 5, 1, tzinfo=timezone.utc))
        request = EstimateRequest(
            currency="CNY",
            as_of=datetime(2026, 7, 15, tzinfo=timezone.utc),
            quotes=(stale, fresh),
        )
        result = estimate_price(request)
        self.assertEqual(1, result.sample_count)
        self.assertEqual(1, result.rejected_count)

        with self.assertRaises(ValueError):
            EstimateRequest.from_dict(
                {
                    "currency": "CNY",
                    "asOf": "2026-07-15T00:00:00Z",
                    "quotes": [
                        {
                            "providerId": "p1",
                            "title": "too big",
                            "condition": "good",
                            "priceMinor": 10**25,
                            "shippingMinor": 0,
                            "currency": "CNY",
                            "observedAt": "2026-07-10T00:00:00Z",
                            "matchConfidence": 0.9,
                            "provenance": "manual",
                            "isLive": False,
                            "disclosure": "manual",
                        }
                    ],
                }
            )


if __name__ == "__main__":
    unittest.main()
