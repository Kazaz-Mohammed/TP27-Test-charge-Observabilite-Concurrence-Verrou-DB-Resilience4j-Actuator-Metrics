package com.example.bookservice.service;

import com.example.bookservice.dto.BorrowResponse;
import com.example.bookservice.model.Book;
import com.example.bookservice.repository.BookRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookService {
    
    private static final Logger logger = LoggerFactory.getLogger(BookService.class);
    
    private final BookRepository bookRepository;
    private final RestTemplate restTemplate;
    private final String pricingServiceUrl;
    private BookService self;

    public BookService(BookRepository bookRepository,
                      @Value("${pricing.service.url}") String pricingServiceUrl) {
        this.bookRepository = bookRepository;
        this.restTemplate = new RestTemplate();
        this.pricingServiceUrl = pricingServiceUrl;
    }

    @Autowired
    public void setSelf(@Lazy BookService self) {
        this.self = self;
    }

    @Transactional
    public BorrowResponse borrowBook(Long bookId) {
        // Use pessimistic lock to prevent concurrent modifications
        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Book not found"));

        if (book.getStock() <= 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Book out of stock");
        }

        // Decrement stock
        book.setStock(book.getStock() - 1);
        bookRepository.save(book);

        // Get price with Resilience4j (Retry + CircuitBreaker + Fallback)
        // Use self-injection to call through Spring proxy so AOP works
        Double price = self.getPriceWithResilience(bookId);

        return new BorrowResponse(book.getId(), book.getTitle(), book.getStock(), price);
    }

    @Retry(name = "pricingService")
    @CircuitBreaker(name = "pricingService", fallbackMethod = "getPriceFallback")
    public Double getPriceWithResilience(Long bookId) {
        try {
            String url = pricingServiceUrl + "/api/pricing/" + bookId;
            logger.debug("Calling pricing service: {}", url);
            Double price = restTemplate.getForObject(url, Double.class);
            return price != null ? price : 0.0;
        } catch (Exception e) {
            logger.warn("Error calling pricing service: {}", e.getMessage());
            throw e;
        }
    }

    public Double getPriceFallback(Long bookId, Exception ex) {
        logger.info("Fallback triggered for bookId: {}, error: {}", bookId, ex.getMessage());
        return 0.0;
    }

    public Book createBook(Book book) {
        return bookRepository.save(book);
    }

    public java.util.List<Book> getAllBooks() {
        return bookRepository.findAll();
    }
}

