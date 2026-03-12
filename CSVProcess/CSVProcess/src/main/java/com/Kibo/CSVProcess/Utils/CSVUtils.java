package com.Kibo.CSVProcess.Utils;


import com.opencsv.CSVReader;
import java.io.FileReader;
import java.util.*;

public class CSVUtils {

    public static List<Map<String, String>> readCsv(String path) {

        List<Map<String, String>> list = new ArrayList<>();

        try (CSVReader reader = new CSVReader(new FileReader(path))) {

            String[] headers = reader.readNext();
            String[] row;

            while ((row = reader.readNext()) != null) {

                Map<String, String> map = new HashMap<>();

                for (int i = 0; i < headers.length && i < row.length; i++) {
                    map.put(headers[i], row[i]);
                }

                list.add(map);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        return list;
    }
}
