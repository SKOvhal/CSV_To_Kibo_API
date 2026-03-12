package com.Kibo.CSVProcess.Runner;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import com.Kibo.CSVProcess.Services.CSVProcessorService;

@Component
public class CSVStartupRunner implements CommandLineRunner {

    @Autowired
    private CSVProcessorService processor;

    @Override
    public void run(String... args) {
        String path = "C:\\Users\\saksh\\Downloads\\input\\single_product.csv";
        processor.processCsv(path);
    }
}
