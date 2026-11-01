# LLM Agent Testing Report

Generated: Fri, 23 Oct 2026 01:15:13 UTC

## Overall Results

| Agent | Model | Reasoning | Success Rate | Average Latency |
|-------|-------|-----------|--------------|-----------------|
| simple | gemini-3.1-flash-lite | false | 7/9 (77.78%) | 4.237s |

**Total**: 7/9 (77.78%) successful tests
**Overall average latency**: 4.237s

## Detailed Results

### simple (gemini-3.1-flash-lite)

#### Basic Tests

| Test | Result | Latency | Error |
|------|--------|---------|-------|
| Answer Stops At The Output Limit | ❌ Fail | 10.758s | Error 503, Message: This model is currently experiencing high demand\. Spikes in demand are usually temporary\. Please try again later\., Status: U... |
| Simple Math | ✅ Pass | 1.776s |  |
| Text Transform Uppercase | ✅ Pass | 3.133s |  |
| Count from 1 to 5 | ❌ Fail | 8.724s | Error 503, Message: This model is currently experiencing high demand\. Spikes in demand are usually temporary\. Please try again later\., Status: U... |
| Math Calculation | ✅ Pass | 2.667s |  |
| Basic Echo Function | ✅ Pass | 0.974s |  |
| Streaming Simple Math Streaming | ✅ Pass | 0.954s |  |
| Streaming Count from 1 to 3 Streaming | ✅ Pass | 6.620s |  |
| Streaming Basic Echo Function Streaming | ✅ Pass | 2.522s |  |

**Summary**: 7/9 (77.78%) successful tests

**Average latency**: 4.237s

---
