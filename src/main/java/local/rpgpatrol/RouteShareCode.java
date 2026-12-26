package local.rpgpatrol;

import java.util.ArrayList;
import java.util.List;

public final class RouteShareCode {
    private static final String PREFIX = "RPGP1:";
    private static final int MAX_POINTS = 4096;

    private RouteShareCode() {}

    public static String encode(RouteStore.Route route) {
        if (route == null) throw new IllegalArgumentException("没有选中的路线");
        Share share = new Share();
        share.name = route.name;
        share.points = route.points;
        return ShareCodeCodec.encode(PREFIX, share);
    }

    public static RouteStore.Route decode(String code) {
        Share share = ShareCodeCodec.decode(PREFIX, code, Share.class);
            if (share == null || share.version == null || share.version != 1
                    || share.name == null || share.points == null
                    || share.points.size() > MAX_POINTS || share.points.contains(null)) {
                throw new IllegalArgumentException("分享码内容无效");
            }
            String name = share.name.trim();
            if (name.isEmpty() || name.length() > 40) throw new IllegalArgumentException("路线名称无效");
            RouteStore.Route route = new RouteStore.Route();
            route.name = name;
            route.points = new ArrayList<>(share.points);
            return route;
    }

    private static final class Share {
        Integer version = 1;
        String name;
        List<RouteStore.Point> points;
    }
}
