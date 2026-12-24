package com.frontline.tickets.apitests.support;

import io.restassured.response.Response;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Sends requests at the same moment, to show the API keeps its promises under a race. */
public final class Parallel {

  private Parallel() {
  }

  /** Sends the same request {@code times} times at once, as a client retrying in a burst would. */
  public static List<Response> repeat(int times, Callable<Response> request) {
    List<Callable<Response>> requests = new ArrayList<>();
    for (int i = 0; i < times; i++) {
      requests.add(request);
    }
    return sendAll(requests);
  }

  /** Sends every request at once and returns every response; a request that throws fails. */
  public static List<Response> sendAll(List<Callable<Response>> requests) {
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      List<Response> responses = new ArrayList<>();
      for (Future<Response> pending : executor.invokeAll(requests)) {
        responses.add(pending.get());
      }
      return List.copyOf(responses);
    } catch (ExecutionException failure) {
      throw new IllegalStateException("A parallel request failed", failure.getCause());
    } catch (InterruptedException interruption) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while sending parallel requests", interruption);
    }
  }
}
