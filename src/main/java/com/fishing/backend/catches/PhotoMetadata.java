package com.fishing.backend.catches;

import com.drew.imaging.ImageMetadataReader;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import com.drew.metadata.exif.GpsDirectory;
import org.locationtech.jts.geom.*;
import java.io.ByteArrayInputStream;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;

record PhotoMetadata(Instant takenAt, Point location, int orientation) {
    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Yekaterinburg");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    static PhotoMetadata read(byte[] bytes) {
        try {
            var metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(bytes));
            var exif = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);
            String date = exif == null ? null : exif.getString(ExifSubIFDDirectory.TAG_DATETIME_ORIGINAL);
            // EXIF OffsetTimeOriginal tag (if missing, use the project's region).
            String offset = exif == null ? null : exif.getString(0x9011);
            Instant takenAt = parseDate(date, offset);
            var gps = metadata.getFirstDirectoryOfType(GpsDirectory.class);
            var geo = gps == null ? null : gps.getGeoLocation();
            Point point = null;
            if (geo != null && (geo.getLatitude()!=0 || geo.getLongitude()!=0) && Double.isFinite(geo.getLatitude()) && Double.isFinite(geo.getLongitude())
                    && Math.abs(geo.getLatitude())<=90 && Math.abs(geo.getLongitude())<=180)
                point = GEOMETRY.createPoint(new Coordinate(geo.getLongitude(), geo.getLatitude()));
            var ifd = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            Integer orientation = ifd == null ? null : ifd.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
            return new PhotoMetadata(takenAt, point, orientation == null ? 1 : orientation);
        } catch (Exception ex) {
            return new PhotoMetadata(null, null, 1);
        }
    }

    static Instant parseDate(String date, String offset) {
        if (date==null) return null;
        try {
            LocalDateTime local = LocalDateTime.parse(date.strip(), DATE);
            Instant instant = offset==null || offset.isBlank() ? local.atZone(DEFAULT_ZONE).toInstant()
                    : local.toInstant(ZoneOffset.of(offset.strip()));
            return local.getYear()>=1900 && !instant.isAfter(Instant.now()) ? instant : null;
        } catch (DateTimeException ex) { return null; }
    }
}
