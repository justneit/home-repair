package com.homerepair.customer.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class VietnameseLocations {

  public record Location(String code, String name) {}

  private record Province(Location location, List<Location> wards) {}

  record AddressLocation(Location province, Location ward) {}

  private final Map<String, Province> byCode;
  private final List<Location> provinces;
  private final Map<String, List<String>> streetsByWard;

  public VietnameseLocations() throws IOException {
    Map<String, Province> loaded = new LinkedHashMap<>();
    try (var reader =
        new BufferedReader(
            new InputStreamReader(
                new ClassPathResource("customer/vietnamese-locations.tsv").getInputStream(),
                StandardCharsets.UTF_8))) {
      Province province = null;
      String line;
      while ((line = reader.readLine()) != null) {
        String[] fields = line.split("\t", 2);
        Location location = new Location(fields[0], fields[1]);
        if (location.code().length() == 2) {
          province = new Province(location, new ArrayList<>());
          loaded.put(location.code(), province);
        } else if (province != null) {
          province.wards().add(location);
        }
      }
    }
    var byName =
        Comparator.comparing(Location::name, Collator.getInstance(Locale.forLanguageTag("vi")));
    loaded.replaceAll((code, province) ->
        new Province(province.location(), province.wards().stream().sorted(byName).toList()));
    byCode = Map.copyOf(loaded);
    provinces = loaded.values().stream().map(Province::location).sorted(byName).toList();
    streetsByWard = loadStreets();
  }

  public List<Location> provinces() {
    return provinces;
  }

  public List<Location> wards(String provinceCode) {
    return province(provinceCode).wards();
  }

  public List<String> streets(String provinceCode, String wardCode) {
    resolve(provinceCode, wardCode);
    return streetsByWard.getOrDefault(wardCode, List.of());
  }

  private static Map<String, List<String>> loadStreets() throws IOException {
    Map<String, List<String>> streets = new HashMap<>();
    var resource = new ClassPathResource("customer/vietnamese-streets-20261129.tsv.gz");
    try (var file = resource.getInputStream();
        var gzip = new GZIPInputStream(file);
        var reader = new BufferedReader(new InputStreamReader(gzip, StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        String[] fields = line.split("\t", 2);
        streets.computeIfAbsent(fields[0], ignored -> new ArrayList<>()).add(fields[1]);
      }
    }
    streets.replaceAll((wardCode, names) -> List.copyOf(names));
    return Map.copyOf(streets);
  }

  AddressLocation resolve(String provinceCode, String wardCode) {
    Province province = province(provinceCode);
    return province.wards().stream()
        .filter(ward -> ward.code().equals(wardCode))
        .findFirst()
        .map(ward -> new AddressLocation(province.location(), ward))
        .orElseThrow(() ->
            new ApiException(
                ErrorCode.VALIDATION_ERROR,
                Map.of("wardCode", "Phường, xã không thuộc tỉnh, thành phố đã chọn.")));
  }

  private Province province(String code) {
    Province province = byCode.get(code);
    if (province == null) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("provinceCode", "Tỉnh, thành phố không hợp lệ."));
    }
    return province;
  }
}
