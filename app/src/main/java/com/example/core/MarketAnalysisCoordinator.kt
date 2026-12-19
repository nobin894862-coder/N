package com.example.core

import kotlin.math.abs

object MarketAnalysisCoordinator {

    data class LocalDecision(
        val direction: SignalDirection,
        val accuracyPct: Int,
        val buyCount: Int,
        val sellCount: Int,
        val neutralCount: Int,
        val matchedCount: Int,
        val matchedPct: Int,
    )

    fun calculateLocalDecision(
        votes: List<StrategyVoteItem>,
        technicals: TechnicalSummary,
        playbook: ProPlaybookReport? = null,
        categoryWeights: Map<StrategyCategory, Double> = emptyMap(),
    ): LocalDecision {
        val buyCount = votes.count { it.direction == SignalDirection.CALL_BUY }
        val sellCount = votes.count { it.direction == SignalDirection.PUT_SELL }
        val neutralCount = votes.count { it.direction == SignalDirection.WAIT_HOLD }

        val buyScore = votes.filter { it.direction == SignalDirection.CALL_BUY }
            .sumOf { it.confidence * (categoryWeights[it.category] ?: 1.0) }
        val sellScore = votes.filter { it.direction == SignalDirection.PUT_SELL }
            .sumOf { it.confidence * (categoryWeights[it.category] ?: 1.0) }
        val activeTotal = (buyScore + sellScore).coerceAtLeast(1.0)
        val dominance = abs(buyScore - sellScore) / activeTotal

        val rawDir = when {
            buyCount >= sellCount + 2 && buyScore > sellScore * 1.08 -> SignalDirection.CALL_BUY
            sellCount >= buyCount + 2 && sellScore > buyScore * 1.08 -> SignalDirection.PUT_SELL
            playbook != null && playbook.trendsAligned && playbook.playbookDirection != SignalDirection.WAIT_HOLD ->
                playbook.playbookDirection
            buyCount > sellCount && buyScore > sellScore * 1.18 -> SignalDirection.CALL_BUY
            sellCount > buyCount && sellScore > buyScore * 1.18 -> SignalDirection.PUT_SELL
            else -> SignalDirection.WAIT_HOLD
        }

        val matchedCount = when (rawDir) {
            SignalDirection.CALL_BUY -> buyCount
            SignalDirection.PUT_SELL -> sellCount
            SignalDirection.WAIT_HOLD -> maxOf(buyCount, sellCount)
        }
        val matchedPct = ((matchedCount.toFloat() / votes.size.coerceAtLeast(1)) * 100f).toInt()

        var confidence = when (rawDir) {
            SignalDirection.CALL_BUY, SignalDirection.PUT_SELL ->
                (54 + dominance * 28 + (technicals.trendStrengthPct / 22.0)).toInt()
            SignalDirection.WAIT_HOLD ->
                (40 + dominance * 14).toInt()
        }

        if (playbook != null && rawDir != SignalDirection.WAIT_HOLD) {
            if (playbook.marketClean) confidence += 3 else confidence -= 6
            if (playbook.trendsAligned && playbook.trend1m == rawDir) confidence += 5
            if (playbook.matchedZonesCount >= 2) confidence += 4
            if (playbook.confirmationPassed) confidence += 3
        }

        return LocalDecision(
            direction = rawDir,
            accuracyPct = if (rawDir == SignalDirection.WAIT_HOLD) {
                confidence.coerceIn(38, 54)
            } else {
                confidence.coerceIn(55, 92)
            },
            buyCount = buyCount,
            sellCount = sellCount,
            neutralCount = neutralCount,
            matchedCount = matchedCount,
            matchedPct = matchedPct,
        )
    }

    fun blendReport(
        id: String,
        broker: Broker,
        market: MarketPair,
        timeframe: TimeframeOption,
        userBias: UserBias,
        dataSourceLabel: String,
        usedSearchFallback: Boolean,
        candles: List<Candle>,
        candles5m: List<Candle>,
        currentPrice: Double,
        medianLivePrice: Double,
        liveQuotes: List<LivePriceSourceQuote>,
        changePct: Double,
        votes: List<StrategyVoteItem>,
        technicals: TechnicalSummary,
        playbook: ProPlaybookReport,
        local: LocalDecision,
        gemini: GeminiVerification,
        backtest: DynamicBacktestReport? = null,
    ): MarketAnalysisReport {
        val rawFinalDirection: SignalDirection
        val rawFinalAccuracy: Int

        if (gemini.ok) {
            when {
                local.direction == gemini.stance && local.direction != SignalDirection.WAIT_HOLD -> {
                    rawFinalDirection = local.direction
                    rawFinalAccuracy = ((local.accuracyPct * 0.50) + (gemini.confidencePct * 0.40) + (playbook.playbookScorePct * 0.10) + 4)
                        .toInt()
                        .coerceIn(62, 95)
                }
                local.direction != SignalDirection.WAIT_HOLD &&
                    gemini.stance != SignalDirection.WAIT_HOLD &&
                    local.direction != gemini.stance -> {
                    // Conflict protection!
                    rawFinalDirection = SignalDirection.WAIT_HOLD
                    rawFinalAccuracy = 42
                }
                local.direction != SignalDirection.WAIT_HOLD && gemini.stance == SignalDirection.WAIT_HOLD -> {
                    if (local.matchedCount >= 14 || (local.accuracyPct >= 68 && playbook.trendsAligned)) {
                        rawFinalDirection = local.direction
                        rawFinalAccuracy = (local.accuracyPct - 6).coerceIn(56, 78)
                    } else {
                        rawFinalDirection = SignalDirection.WAIT_HOLD
                        rawFinalAccuracy = 48
                    }
                }
                local.direction == SignalDirection.WAIT_HOLD && gemini.stance != SignalDirection.WAIT_HOLD -> {
                    if (gemini.confidencePct >= 64) {
                        rawFinalDirection = gemini.stance
                        rawFinalAccuracy = (gemini.confidencePct - 4).coerceIn(56, 78)
                    } else {
                        rawFinalDirection = SignalDirection.WAIT_HOLD
                        rawFinalAccuracy = 48
                    }
                }
                else -> {
                    rawFinalDirection = SignalDirection.WAIT_HOLD
                    rawFinalAccuracy = 46
                }
            }
        } else {
            // Without Gemini council (e.g. local-only APK), never silence a clear strategy edge into WAIT!
            val clearEdge = kotlin.math.abs(local.buyCount - local.sellCount) >= 3
            rawFinalDirection = if (!playbook.marketClean && !clearEdge && playbook.matchedZonesCount < 2) {
                SignalDirection.WAIT_HOLD
            } else {
                local.direction
            }
            rawFinalAccuracy = if (rawFinalDirection == SignalDirection.WAIT_HOLD) {
                local.accuracyPct.coerceIn(38, 54)
            } else {
                if (!playbook.marketClean) (local.accuracyPct - 5).coerceIn(55, 76) else local.accuracyPct
            }
        }

        val finalDirection = rawFinalDirection
        val finalAccuracy = if (finalDirection == SignalDirection.WAIT_HOLD) {
            rawFinalAccuracy.coerceIn(38, 54)
        } else {
            rawFinalAccuracy.coerceIn(55, 95)
        }

        // User's Own Signal Cross-Check Logic
        val biasDir = when (userBias) {
            UserBias.UP_BUY -> SignalDirection.CALL_BUY
            UserBias.DOWN_SELL -> SignalDirection.PUT_SELL
            UserBias.NONE -> null
        }

        val userBiasMatched: Boolean
        val biasTitleBn: String
        val biasDetailBn: String
        val biasCombinedAccuracy: Int

        when {
            biasDir == null -> {
                userBiasMatched = false
                biasTitleBn = ""
                biasDetailBn = ""
                biasCombinedAccuracy = finalAccuracy
            }
            finalDirection == biasDir -> {
                userBiasMatched = true
                // Transparent combined confidence boost when trader analysis + 30 strategies + MTF + 4 AI agents agree!
                val extraBoost = (if (playbook.trendsAligned) 4 else 2) + (if (playbook.matchedZonesCount >= 2) 3 else 0)
                biasCombinedAccuracy = (finalAccuracy + extraBoost).coerceIn(78, 92)
                biasTitleBn = "দুর্দান্ত ম্যাচ! আপনার ও অ্যাপের সিগন্যাল এক (${biasDir.labelEn}) ✓"
                biasDetailBn = "আপনার নিজস্ব বিশ্লেষণ, ${local.matchedCount}/৩০ স্ট্র্যাটেজি ও ৪-এজেন্ট কাউন্সিল একই দিকে ভোট দিয়েছে। সম্মিলিত কনফিডেন্স: $biasCombinedAccuracy%!"
            }
            finalDirection == SignalDirection.WAIT_HOLD -> {
                userBiasMatched = false
                biasCombinedAccuracy = (finalAccuracy - 4).coerceIn(35, 55)
                biasTitleBn = "সতর্কতা: অ্যাপ এখন অপেক্ষা (WAIT) করতে বলছে"
                biasDetailBn = "আপনার সিগন্যাল ${biasDir.labelEn} হলেও মার্কেটে পর্যাপ্ত কনফ্লুয়েন্স পাওয়া যায়নি (${playbook.matchedZonesCount}/৫ জোন মিলেছে)। ছোট রিস্কে বা স্কিপ করে চলুন।"
            }
            else -> {
                userBiasMatched = false
                biasCombinedAccuracy = 38
                biasTitleBn = "সতর্কতা: বিপরীত সিগন্যাল! (CONFLICT ⚠)"
                biasDetailBn = "আপনি ভেবেছেন ${biasDir.labelEn}, কিন্তু ৩০ স্ট্র্যাটেজি ও ৪-এজেন্ট কাউন্সিল বলছে ${finalDirection.labelEn}! মূলধন বাঁচাতে এই ট্রেড স্কিপ করাই বুদ্ধিমানের কাজ।"
            }
        }

        val matchedCount = when (finalDirection) {
            SignalDirection.CALL_BUY -> local.buyCount
            SignalDirection.PUT_SELL -> local.sellCount
            SignalDirection.WAIT_HOLD -> local.matchedCount
        }
        val matchedPct = ((matchedCount.toFloat() / votes.size.coerceAtLeast(1)) * 100f).toInt()

        // Dynamic ATR-based Stop Loss & Take Profit (Pro 1:1.8 R:R)
        val atrBase = technicals.atr14.coerceAtLeast(market.pipSize * 4.0)
        val slDist = atrBase * when (timeframe) {
            TimeframeOption.M1, TimeframeOption.M2 -> 1.15
            TimeframeOption.M3, TimeframeOption.M5 -> 1.45
            TimeframeOption.M15, TimeframeOption.M30 -> 1.85
            TimeframeOption.H1 -> 2.2
        }
        val tpDist = slDist * 1.8

        val stopLoss: Double
        val takeProfit: Double
        val rrText: String
        when (finalDirection) {
            SignalDirection.CALL_BUY -> {
                stopLoss = (currentPrice - slDist).coerceAtLeast(market.pipSize)
                takeProfit = currentPrice + tpDist
                rrText = "1 : 1.8"
            }
            SignalDirection.PUT_SELL -> {
                stopLoss = currentPrice + slDist
                takeProfit = (currentPrice - tpDist).coerceAtLeast(market.pipSize)
                rrText = "1 : 1.8"
            }
            SignalDirection.WAIT_HOLD -> {
                stopLoss = (currentPrice - slDist).coerceAtLeast(market.pipSize)
                takeProfit = currentPrice + slDist
                rrText = "অপেক্ষা করুন"
            }
        }

        val entryPlanBn = when (finalDirection) {
            SignalDirection.CALL_BUY ->
                "1m/5m ট্রেন্ড ও জোন দেখে 5s চার্টে বুলিশ কনফার্মেশন (আগের ক্যান্ডেলের হাই ব্রেক) পেলেই পরবর্তী ${timeframe.labelBn} (বা 1m Expiry) BUY এন্ট্রি নিন। ঝুঁকি: ১%–৫%।"
            SignalDirection.PUT_SELL ->
                "1m/5m ট্রেন্ড ও জোন দেখে 5s চার্টে বিয়ারিশ কনফার্মেশন (আগের ক্যান্ডেলের লো ব্রেক) পেলেই পরবর্তী ${timeframe.labelBn} (বা 1m Expiry) SELL এন্ট্রি নিন। ঝুঁকি: ১%–৫%।"
            SignalDirection.WAIT_HOLD ->
                "মার্কেট এখন পরিষ্কার নয় বা সিগন্যাল বিপরীত। ন্যূনতম ২টি জোন ও 1m+5m ট্রেন্ড একসাথে না মেলা পর্যন্ত ট্রেড স্কিপ করুন।"
        }

        return MarketAnalysisReport(
            id = id,
            broker = broker,
            market = market,
            timeframe = timeframe,
            dataSourceLabel = dataSourceLabel,
            usedSearchFallback = usedSearchFallback,
            candles = candles,
            candles5m = candles5m,
            currentPrice = currentPrice,
            medianLivePrice = medianLivePrice,
            liveQuotes = liveQuotes,
            priceChangePct = changePct,
            direction = finalDirection,
            accuracyPct = finalAccuracy,
            userBias = userBias,
            userBiasMatched = userBiasMatched,
            biasMatchTitleBn = biasTitleBn,
            biasMatchDetailBn = biasDetailBn,
            biasCombinedAccuracyPct = biasCombinedAccuracy,
            entryPrice = currentPrice,
            stopLoss = stopLoss,
            takeProfit = takeProfit,
            riskRewardRatio = rrText,
            expirySec = timeframe.expirySec,
            entryPlanBn = entryPlanBn,
            strategyVotes = votes,
            buyCount = local.buyCount,
            sellCount = local.sellCount,
            neutralCount = local.neutralCount,
            matchedStrategiesCount = matchedCount,
            matchedStrategiesPct = matchedPct,
            technicals = technicals,
            playbook = playbook,
            gemini = gemini,
            backtest = backtest,
        )
    }
}
