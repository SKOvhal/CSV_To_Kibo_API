
package com.Kibo.CSVProcess.Services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.Kibo.CSVProcess.Utils.CSVUtils;
import com.Kibo.CSVProcess.Config.KiboConfig;
import com.kibocommerce.sdk.catalogadministration.api.ProductsApi;
import com.kibocommerce.sdk.common.KiboConfiguration;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

@Service
public class CSVProcessorService {

    @Autowired
    private KiboConfig kiboConfig;

    @Autowired
    private AttributeService attributeService;

    @Autowired
    private ProductTypeService productTypeService;

    @Autowired
    private ProductBuilderService builderService;

    @Autowired
    private ChunkExecutorService chunkExecutor;

    public void processCsv(String path) {

        long start = System.currentTimeMillis();

        KiboConfiguration config = kiboConfig.getConfiguration();
        ProductsApi productsApi = new ProductsApi(config);

        // ✅ Read CSV and remove blank rows
        List<Map<String, String>> rows = CSVUtils.readCsv(path)
                .stream()
                .filter(r -> r.get("operation") != null && !r.get("operation").isBlank())
                .toList();

        if (rows == null || rows.isEmpty()) {
            System.out.println("CSV empty.");
            return;
        }
        
        String operation = rows.get(0).get("operation");

        if (!"delete".equalsIgnoreCase(operation)) {

        int masterCatalogId = Integer.parseInt(rows.get(0).get("masterCatalogId"));
        String productTypeName = rows.get(0).get("productTypeName");

        var productType = productTypeService.ensureProductTypeExists(productTypeName);
        int productTypeId = productType.getId();

        System.out.println("Step 1: Processing attributes...");

    /*    for (String column : rows.get(0).keySet()) {

            if (!column.startsWith("tenant~")) continue;

            attributeService.createAttributeIfNotExists(
                    column,
                    rows.get(0).get(column),
                    masterCatalogId);

            attributeService.attachAttributeToProductType(
                    productTypeId,
                    column);
        }      */
        
        for (String column : rows.get(0).keySet()) {

            if (!column.startsWith("tenant~")) continue;

            String value = rows.get(0).get(column);

            // 🔥 Detect EXTRA attribute (Yes/No values)
            if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {

                attributeService.createExtraAttributeIfNotExists(
                        column,
                        masterCatalogId);

                attributeService.attachExtraToProductType(
                        productTypeId,
                        column);
            }

            // 🔥 Otherwise treat as PROPERTY
            else {

                attributeService.createAttributeIfNotExists(
                        column,
                        value,
                        masterCatalogId);

                attributeService.attachAttributeToProductType(
                        productTypeId,
                        column);
            }
        }
        }

        System.out.println("Step 2: Processing products...");

        // ✅ Total operations in CSV (create + update + delete)
        final int totalOperations = rows.size();

        // ✅ Success counter
        final int[] successCount = {0};

        int chunkSize = 50;

        List<List<Map<String, String>>> allChunks = new ArrayList<>();

        for (int i = 0; i < rows.size(); i += chunkSize) {

            int end = Math.min(i + chunkSize, rows.size());

            List<Map<String, String>> chunk =
                    new ArrayList<>(rows.subList(i, end));

            allChunks.add(chunk);
        }

        // ✅ Submit chunks for processing
        for (List<Map<String, String>> chunk : allChunks) {

            chunkExecutor.processChunk(
                    chunk,
                    builderService,
                    productsApi,
                    successCount);
        }

        // ✅ Wait for all threads
        chunkExecutor.waitForCompletion();

        long end = System.currentTimeMillis();

        System.out.println("All products processed in "
                + (end - start) / 1000 + " seconds");

        // ✅ Move file only if ALL operations succeed
        if (successCount[0] == totalOperations) {

            moveFileToRawFolder(path);

        } else {

            System.out.println("Not all operations succeeded ("
                    + successCount[0] + "/" + totalOperations
                    + "). File not moved.");
        }
    }

    private void moveFileToRawFolder(String path) {

        try {

            File sourceFile = new File(path);

            File rawFolder = new File(
                    "C:\\Users\\saksh\\Downloads\\Processed_Files\\");

            if (!rawFolder.exists()) {
                rawFolder.mkdirs();
            }

            Path targetPath =
                    new File(rawFolder, sourceFile.getName()).toPath();

            // Windows file lock safety
            Thread.sleep(200);

            Files.move(
                    sourceFile.toPath(),
                    targetPath,
                    StandardCopyOption.REPLACE_EXISTING);

            System.out.println("File moved to processed folder.");

        } catch (Exception e) {

            System.out.println("Error moving file: " + e.getMessage());
        }
    }
}
