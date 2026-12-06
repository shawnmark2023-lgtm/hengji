from __future__ import annotations

import math
from datetime import datetime, timedelta
from decimal import Decimal, ROUND_HALF_UP
from statistics import fmean

from .contracts import EstimateRequest, MarketQuote, PriceEstimate, Provenance

_MAD_SIGMA_FACTOR = Decimal("3.5") * Decimal("1.4826")
_IQR_OUTLIER_FACTOR = Decimal("1.5")


def estimate_price(request: EstimateRequest) -> PriceEstimate:
    earliest_allowed = request.as_of - timedelta(days=request.max_quote_age_days)
    eligible = [
        quote
        for quote in request.quotes
        if quote.currency == request.currency
        and quote.match_confidence >= request.minimum_match_confidence
        and earliest_allowed <= quote.observed_at <= request.as_of
    ]
    filtered = _remove_outliers(eligible)
    rejected_count = len(request.quotes) - len(filtered)
    confidence = _confidence(filtered, request.as_of, request.freshness_half_life_days)
    confidence_band = "high" if confidence >= 0.72 else "medium" if confidence >= 0.45 else "low"
    can_show_point = len(filtered) >= 3 and confidence_band != "low"
    prices = sorted(quote.delivered_price_minor for quote in filtered)
    includes_demo = any(quote.provenance is Provenance.DEMO_NON_LIVE for quote in filtered)
    is_live = bool(filtered) and all(
        quote.is_live and quote.provenance is Provenance.OFFICIAL_OR_CONTRACTED_API for quote in filtered
    )
    disclosure = (
        "包含演示行情，非实时；仅用于体验估值流程。"
        if includes_demo
        else "手工/历史报价，不代表实时成交价。"
        if not is_live
        else "来自已配置的官方或签约 API；报价仍可能延迟。"
    )
    return PriceEstimate(
        currency=request.currency,
        sample_count=len(filtered),
        rejected_count=rejected_count,
        median_minor=_quantile(prices, Decimal("0.5")) if can_show_point else None,
        lower_quartile_minor=_quantile(prices, Decimal("0.25")) if prices else None,
        upper_quartile_minor=_quantile(prices, Decimal("0.75")) if prices else None,
        confidence=confidence,
        confidence_band=confidence_band,
        live=is_live,
        disclosure=disclosure,
        calculated_at=request.as_of,
    )


def _median_decimal(sorted_values: list[int]) -> Decimal:
    mid = len(sorted_values) // 2
    if len(sorted_values) % 2 == 1:
        return Decimal(sorted_values[mid])
    return (Decimal(sorted_values[mid - 1]) + Decimal(sorted_values[mid])) / Decimal(2)


def _remove_outliers(quotes: list[MarketQuote]) -> list[MarketQuote]:
    if len(quotes) < 5:
        return quotes
    sorted_values = sorted(quote.delivered_price_minor for quote in quotes)
    center = _median_decimal(sorted_values)
    sorted_deviations = sorted(abs(Decimal(value) - center) for value in sorted_values)
    mid = len(sorted_deviations) // 2
    mad = (
        sorted_deviations[mid]
        if len(sorted_deviations) % 2 == 1
        else (sorted_deviations[mid - 1] + sorted_deviations[mid]) / Decimal(2)
    )
    if mad == 0:
        q1 = Decimal(_quantile(sorted_values, Decimal("0.25")))
        q3 = Decimal(_quantile(sorted_values, Decimal("0.75")))
        iqr = q3 - q1
        if iqr > 0:
            lower = q1 - _IQR_OUTLIER_FACTOR * iqr
            upper = q3 + _IQR_OUTLIER_FACTOR * iqr
            return [quote for quote in quotes if lower <= Decimal(quote.delivered_price_minor) <= upper]
        if center != 0:
            band = max(Decimal(1), (abs(center) * Decimal("0.2")).quantize(Decimal("1"), rounding=ROUND_HALF_UP))
        else:
            band = Decimal(0)
        return [quote for quote in quotes if abs(Decimal(quote.delivered_price_minor) - center) <= band]
    threshold = _MAD_SIGMA_FACTOR * mad
    return [quote for quote in quotes if abs(Decimal(quote.delivered_price_minor) - center) <= threshold]


def _confidence(quotes: list[MarketQuote], as_of: datetime, half_life_days: int) -> float:
    if not quotes:
        return 0.0
    freshness_scores: list[float] = []
    for quote in quotes:
        age_days = max(0.0, (as_of - quote.observed_at).total_seconds() / 86_400)
        freshness_scores.append(math.exp(-math.log(2) * age_days / half_life_days))
    match_score = fmean(quote.match_confidence for quote in quotes)
    freshness_score = fmean(freshness_scores)
    sample_score = min(1.0, len(quotes) / 8)
    provider_score = min(1.0, len({quote.provider_id for quote in quotes}) / 3)
    return max(0.0, min(1.0, 0.4 * match_score + 0.3 * freshness_score + 0.2 * sample_score + 0.1 * provider_score))


def _quantile(sorted_values: list[int], probability: Decimal) -> int:
    if not sorted_values:
        raise ValueError("cannot calculate a quantile of an empty list")
    if len(sorted_values) == 1:
        return sorted_values[0]
    position = Decimal(len(sorted_values) - 1) * probability
    lower_index = int(position.to_integral_value(rounding="ROUND_FLOOR"))
    upper_index = int(position.to_integral_value(rounding="ROUND_CEILING"))
    if lower_index == upper_index:
        return sorted_values[lower_index]
    lower = Decimal(sorted_values[lower_index])
    upper = Decimal(sorted_values[upper_index])
    fraction = position - Decimal(lower_index)
    interpolated = lower + (upper - lower) * fraction
    return int(interpolated.quantize(Decimal("1"), rounding=ROUND_HALF_UP))
