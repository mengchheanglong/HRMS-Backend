package com.kit.hrms.common.utils;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Turns the page, size and sort parameters into a safe {@link Pageable}. */
public final class PageQuery {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private PageQuery() {
    }

    /**
     * @param sortParameters values such as {@code fullName,asc}, as given by {@code request.getParameterValues("sort")}
     * @param allowed API field name to entity property; any other field is refused
     */
    public static Pageable of(Integer page, Integer size, String[] sortParameters, Map<String, String> allowed,
            Sort defaultSort) {
        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? DEFAULT_SIZE : size;
        if (pageNumber < 0 || pageSize < 1 || pageSize > MAX_SIZE) {
            throw new AppException(CommonErrorCode.MALFORMED_REQUEST, "The page or size is out of range.");
        }
        List<Sort.Order> orders = new ArrayList<>();
        for (String parameter : sortParameters == null ? new String[0] : sortParameters) {
            String[] parts = parameter.split(",", -1);
            String property = allowed.get(parts[0]);
            boolean directionValid = parts.length == 1
                    || (parts.length == 2 && (parts[1].equals("asc") || parts[1].equals("desc")));
            if (property == null || !directionValid) {
                throw new AppException(CommonErrorCode.MALFORMED_REQUEST, "The sort field is not supported.");
            }
            boolean descending = parts.length == 2 && parts[1].equals("desc");
            orders.add(descending ? Sort.Order.desc(property) : Sort.Order.asc(property));
        }
        Sort sort = orders.isEmpty() ? defaultSort : Sort.by(orders);
        return PageRequest.of(pageNumber, pageSize, sort.and(Sort.by("id")));
    }
}
