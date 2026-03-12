
package com.Kibo.CSVProcess.Services;

import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.kibocommerce.sdk.catalogadministration.api.ProductsApi;
import com.kibocommerce.sdk.catalogadministration.models.CatalogAdminsProduct;
import com.kibocommerce.sdk.common.ApiException;

import jakarta.annotation.PreDestroy;

@Service
public class ChunkExecutorService {

	// 🔥 Sandbox-safe thread pool
	private final ExecutorService executor = new ThreadPoolExecutor(4, 4, 60L, TimeUnit.SECONDS,
			new LinkedBlockingQueue<>(100), new ThreadPoolExecutor.CallerRunsPolicy());

	// 🔥 Rate limiter (max 5 concurrent API calls)
	private final Semaphore rateLimiter = new Semaphore(5);

	// ------------------------ PUBLIC ------------------------
	public void processChunk(List<Map<String, String>> chunk, ProductBuilderService builder, ProductsApi productsApi,
			int[] successCount) {

		// CREATE
		List<Map<String, String>> createRows = chunk.stream().filter(r -> "create".equalsIgnoreCase(r.get("operation")))
				.collect(Collectors.toList());

		for (Map<String, String> row : createRows) {
			executor.submit(() -> processCreate(row, builder, productsApi, successCount));
		}

		// UPDATE VARIATIONS
		List<Map<String, String>> updateRowsVariations = chunk.stream()
				.filter(r -> "updateVariation".equalsIgnoreCase(r.get("operation"))).collect(Collectors.toList());

		Map<String, List<Map<String, String>>> updatesByProduct = updateRowsVariations.stream()
				.collect(Collectors.groupingBy(r -> r.get("productCode")));

		for (Map.Entry<String, List<Map<String, String>>> entry : updatesByProduct.entrySet()) {

			String productCode = entry.getKey();
			List<Map<String, String>> variations = entry.getValue();

			executor.submit(() -> processUpdateVariations(productCode, variations, builder, successCount));
		}

		// DELETE
		List<Map<String, String>> deleteRows = chunk.stream().filter(r -> "delete".equalsIgnoreCase(r.get("operation")))
				.collect(Collectors.toList());

		for (Map<String, String> row : deleteRows) {
			executor.submit(() -> processDelete(row, builder, successCount));
		}

		// UPDATE PRODUCT

		List<Map<String, String>> updateRowsProduct = chunk.stream()
				.filter(r -> "update".equalsIgnoreCase(r.get("operation"))).collect(Collectors.toList());

		for (Map<String, String> row : updateRowsProduct) {

			executor.submit(() -> processUpdateProduct(row, builder, productsApi, successCount));
		}
	}

	// ------------------------ CREATE ------------------------
	private void processCreate(Map<String, String> row, ProductBuilderService builder, ProductsApi productsApi,
			int[] successCount) {

		try {

			acquireRateLimit();

			executeWithRetry(() -> {

				try {

					String productCode = row.get("productCode");

					CatalogAdminsProduct product = builder.buildProduct(row);

					productsApi.addProduct(product);

					System.out.println("CREATED: " + productCode);

					synchronized (successCount) {
						successCount[0]++;
					}

				} catch (ApiException e) {

					if (e.getCode() == 409) {

						System.out.println("Product already exists: " + row.get("productCode") + ", skipping creation");

					} else {

						throw new RuntimeException(e);
					}
				}
			});

			Thread.sleep(150);

		} catch (InterruptedException ie) {

			Thread.currentThread().interrupt();
			System.out.println("Thread interrupted for product: " + row.get("productCode"));

		} catch (Exception e) {

			handleException(row, e);

		} finally {

			rateLimiter.release();
		}
	}

	// ------------------------ UPDATE VARIATIONS------------------------
	/*
	 * private void processUpdateVariations(String productCode, List<Map<String,
	 * String>> variations, ProductBuilderService builder, int[] successCount) {
	 * 
	 * for (Map<String, String> v : variations) {
	 * 
	 * try {
	 * 
	 * acquireRateLimit();
	 * 
	 * executeWithRetry(() -> {
	 * 
	 * try {
	 * 
	 * builder.updateVariation( productCode, v.get("variationkey"), true,
	 * v.get("fulfillmentTypesSupported"));
	 * 
	 * System.out.println("UPDATED: " + v.get("variationkey") + " for " +
	 * productCode);
	 * 
	 * synchronized (successCount) { successCount[0]++; }
	 * 
	 * } catch (Exception e) {
	 * 
	 * throw new RuntimeException(e); } });
	 * 
	 * Thread.sleep(150);
	 * 
	 * } catch (InterruptedException ie) {
	 * 
	 * Thread.currentThread().interrupt();
	 * System.out.println("Thread interrupted for product: " + productCode);
	 * 
	 * } catch (Exception e) {
	 * 
	 * handleException(v, e);
	 * 
	 * } finally {
	 * 
	 * rateLimiter.release(); } } }
	 */

	private void processUpdateVariations(String productCode, List<Map<String, String>> variations,
			ProductBuilderService builder, int[] successCount) {

		for (Map<String, String> v : variations) {

			String variationKey = v.get("variationkey");

            // 🔹 Skip invalid variation rows
			if (variationKey == null || variationKey.trim().isEmpty()) {
				continue;
			}

			try {

				acquireRateLimit();

				executeWithRetry(() -> {

					try {

						builder.updateVariation(productCode, variationKey, true, v.get("fulfillmentTypesSupported"));

						System.out.println("UPDATED: " + variationKey + " for " + productCode);

						synchronized (successCount) {
							successCount[0]++;
						}

					} catch (Exception e) {

						throw new RuntimeException(e);
					}
				});

				Thread.sleep(150);

			} catch (InterruptedException ie) {

				Thread.currentThread().interrupt();
				System.out.println("Thread interrupted for product: " + productCode);

			} catch (Exception e) {

				handleException(v, e);

			} finally {

				rateLimiter.release();
			}
		}
	}

	// ------------------------ DELETE ------------------------
	private void processDelete(Map<String, String> row, ProductBuilderService builder, int[] successCount) {

		try {

			acquireRateLimit();

			executeWithRetry(() -> {

				String productCode = row.get("productCode");

				builder.deleteProduct(productCode);

				System.out.println("DELETED: " + productCode);

				synchronized (successCount) {
					successCount[0]++;
				}
			});

			Thread.sleep(150);

		} catch (InterruptedException ie) {

			Thread.currentThread().interrupt();
			System.out.println("Thread interrupted for product: " + row.get("productCode"));

		} catch (Exception e) {

			handleException(row, e);

		} finally {

			rateLimiter.release();
		}
	}

	// ------------------------ UPDATE PRODUCT ------------------------

	private void processUpdateProduct(Map<String, String> row, ProductBuilderService builder, ProductsApi productsApi,
			int[] successCount) {

		try {

			acquireRateLimit();

			executeWithRetry(() -> {

				try {

					String productCode = row.get("productCode");

					CatalogAdminsProduct product = builder.buildProduct(row);

					productsApi.updateProduct(productCode, product);

					System.out.println("UPDATED: " + productCode);

					synchronized (successCount) {
						successCount[0]++;
					}

				} catch (Exception e) {

					throw new RuntimeException(e);
				}

			});

			Thread.sleep(150);

		} catch (InterruptedException ie) {

			Thread.currentThread().interrupt();

		} catch (Exception e) {

			handleException(row, e);

		} finally {

			rateLimiter.release();
		}
	}

	// ------------------------ RETRY ------------------------
	private void executeWithRetry(Runnable apiCall) throws Exception {

		int maxRetries = 5;
		int attempt = 0;

		while (attempt < maxRetries) {

			try {

				apiCall.run();
				return;

			} catch (RuntimeException e) {

				Throwable cause = e.getCause();

				if (cause instanceof ApiException apiEx) {

					if (apiEx.getCode() == 429) {

						int backoff = 2000 * (attempt + 1);

						System.out.println("429 received. Retrying in " + backoff + " ms");

						Thread.sleep(backoff);

						attempt++;
						continue;

					} else {

						throw apiEx;
					}

				} else {

					throw e;
				}
			}
		}

		throw new RuntimeException("Max retries exceeded for API call.");
	}

	private void acquireRateLimit() throws InterruptedException {
		rateLimiter.acquire();
	}

	private void handleException(Map<String, String> row, Exception e) {

		Throwable cause = e.getCause();

		String productCode = row.get("productCode");

		if (cause instanceof ApiException apiEx) {

			System.out.println("API Error for product: " + productCode + " → " + apiEx.getMessage());

		} else {

			System.out.println("Error for product: " + productCode + " → " + e.getMessage());
		}
	}

	// ------------------------ LIFECYCLE ------------------------
	public void waitForCompletion() {

		executor.shutdown();

		try {

			if (!executor.awaitTermination(2, TimeUnit.HOURS)) {

				executor.shutdownNow();
			}

		} catch (InterruptedException e) {

			executor.shutdownNow();
			Thread.currentThread().interrupt();
		}
	}

	@PreDestroy
	public void shutdown() {
		executor.shutdownNow();
	}
}