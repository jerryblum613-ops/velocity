# How to read a Velocity result

The number is a local rule of thumb about this particular internet path. It is neither a ranking of subscribers nor a radio signal score. It is not calibrated against a representative population.

## Score out of 100

Each row scores from zero to 100. Clamp each component before combining it.

| Measurement | Weight | Conversion |
|---|---:|---|
| Sustained download | 25 | 100 × ln(1 + Mbps) / ln(101) |
| Sustained upload | 15 | 100 × ln(1 + Mbps) / ln(21) |
| Median idle HTTP time | 15 | Full at 20 ms, zero at 200 ms |
| Median HTTP time during download | 10 | Full at 40 ms, zero at 300 ms |
| Median HTTP time during upload | 10 | Full at 40 ms, zero at 300 ms |
| Typical idle jitter | 10 | Full at 5 ms, zero at 60 ms |
| HTTP response rate | 15 | Zero at 80%, full at 100%, at least eight completed checks |

Times, jitter and response rates interpolate linearly. Jitter is the median absolute change between adjacent successful idle replies. Failed probes break adjacency. Idle jitter contributes ten points and cannot cap the entire score. Loaded jitter is reported separately. See the [measurement audit](MEASUREMENT.md). The response rate counts successes among recorded idle and loaded checks, excluding warm-up and cancelled in-flight checks. HTTP failures can include server errors. They do not establish packet loss.

Divide the weighted sum by the sum of available weights. Round to the nearest integer. Missing values are excluded and the result is marked partial. Apply the lowest applicable ceiling below. The worse available loaded median sets the busy time. Reply-rate ceilings require at least two missed checks. A single miss still affects the weighted response score.

| Maximum | Idle at least | Busy at least | Replies below | Download below | Upload below |
|---|---:|---:|---:|---:|---:|
| 74 | 90 ms | 150 ms | — | — | — |
| 59 | 150 ms | 250 ms | 97% | 5 Mbps | 2 Mbps |
| 39 | 250 ms | 500 ms | 90% | 2 Mbps | 0.5 Mbps |

The breakdown shows three separate weighted means before overall caps. Throughput uses download and upload. Responsiveness uses idle and both loaded medians. Stability uses idle variation and the HTTP reply rate. Missing weights are excluded within each group. The three ratings are diagnostic and equally labeled, but the overall result uses the original factor weights.

An increase of 100 ms or more under load also caps the score at 74. Excellent starts at 90, Very good at 75, Good at 60 and Fair at 40. Below 40 is Poor. The limits are product choices designed to expose a weak link even on a fast line. They are not an industry standard. Signal strength is reported separately. Completed Stability sessions show a partial timing score using the median successful probe time, jitter between adjacent successful probes and the reply rate. A room survey reports only signal strength.

Activity checks use the targets shown in each expanded row. A reading below 65% of a minimum, or with the target less than 65% of an observed delay, is Limited. Missing a target by less is Borderline. Less than 95% replies with two or more misses is Limited for interactive activities. A Good fit meets the available targets. This is an estimate, especially when a timing measurement is missing.

## Comparisons

Personal comparisons match transport, visible network name, endpoint, reported edge and IP family, data limit and test mode. Previous and prior best use earlier saved matches. The median needs three earlier matches in the preceding 30 days. Hidden names, hotspots and shared network names can group unrelated connections. History trends compare equally sized oldest and newest halves of the filtered data, omitting the center observation for an odd count. Local six-hour time blocks appear only if two or more have at least three observations each.

Plan percentages use the currently entered plan in decimal Mbps. They can exceed 100%. Wi-Fi conditions, other devices, provider scheduling, server load and client limitations all affect throughput. The estimator uses decimal GB × 8,000 / sustained Mbps in seconds. It omits protocol overhead and assumes constant rate.

## Dated country references

The following are individually cited national download medians from the internet connection speeds sections of DataReportal's Digital 2026 country reports, reporting Ookla measurements in late 2025. Figures are historical and offline. They are not live data. Open a report from the country selector to check the original notes.

| Country and publication | Fixed Mbps | Mobile Mbps |
|---|---:|---:|
| [Israel, 8 Nov 2025](https://datareportal.com/reports/digital-2026-israel) | 256.99 | 60.38 |
| [United States, 5 Nov 2025](https://datareportal.com/reports/digital-2026-united-states-of-america) | 285.59 | 154.48 |
| [United Kingdom, 5 Nov 2025](https://datareportal.com/reports/digital-2026-united-kingdom) | 143.83 | 68.55 |
| [Canada, 5 Nov 2025](https://datareportal.com/reports/digital-2026-canada) | 235.44 | 86.23 |
| [India, 5 Nov 2025](https://datareportal.com/reports/digital-2026-india) | 59.07 | 131.77 |
| [Australia, 5 Nov 2025](https://datareportal.com/reports/digital-2026-australia) | 95.29 | 122.20 |

No underlying test dataset is distributed. These citations do not imply affiliation, endorsement or a live data licence. Mobile refers to cellular transfers. Wi-Fi and Ethernet use fixed broadband as a reference, even though some routers use mobile backhaul. Locale suggests a comparison country only. Users can select a different one or personal only. There is no national upload, VPN, unknown transport or unsupported country estimate. No percentile can be inferred from a median. Velocity's measurement servers, sampling and methodology differ from those in the source reports.
