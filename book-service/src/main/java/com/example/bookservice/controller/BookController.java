package com.example.bookservice.controller;

import com.example.bookservice.dto.BorrowResponse;
import com.example.bookservice.model.Book;
import com.example.bookservice.service.BookService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/books")
public class BookController {
    
    private final BookService bookService;

    public BookController(BookService bookService) {
        this.bookService = bookService;
    }

    @PostMapping
    public ResponseEntity<Book> createBook(@RequestBody Book book) {
        Book created = bookService.createBook(book);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<Book>> getAllBooks() {
        List<Book> books = bookService.getAllBooks();
        return ResponseEntity.ok(books);
    }

    @PostMapping("/{id}/borrow")
    public ResponseEntity<BorrowResponse> borrowBook(@PathVariable Long id) {
        BorrowResponse response = bookService.borrowBook(id);
        return ResponseEntity.ok(response);
    }
}

